package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class FinanceController {
    private final OrderRepository orders;
    private final OrderPaymentRepository payments;
    private final UserRepository users;

    public FinanceController(OrderRepository orders, OrderPaymentRepository payments, UserRepository users) {
        this.orders = orders;
        this.payments = payments;
        this.users = users;
    }

    public record AddPaymentRequest(@NotNull @DecimalMin("0.01") BigDecimal amount) {}
    public record PaymentResponse(Long id, Long orderId, String title, String clientName,
                                  BigDecimal amount, java.time.Instant paidAt) {}
    public record OrderBalance(Long id, String title, String clientName, String orderType,
                               String status, BigDecimal agreedPrice, BigDecimal paidAmount,
                               BigDecimal balance) {}
    public record MonthRevenue(String month, BigDecimal received) {}
    public record TypeRevenue(String orderType, BigDecimal received) {}
    public record PaymentDetails(BigDecimal agreedPrice, BigDecimal paidAmount, BigDecimal balance,
                                 List<PaymentResponse> payments) {}
    public record FinanceSummary(BigDecimal totalReceived, BigDecimal monthReceived,
                                 BigDecimal outstanding, long ordersWithBalance,
                                 List<TypeRevenue> byOrderType, List<MonthRevenue> monthly,
                                 List<PaymentResponse> recentPayments, List<OrderBalance> orders) {}

    @GetMapping("/finance")
    @Transactional(readOnly = true)
    public FinanceSummary summary(Authentication auth) {
        AppUser artist = currentArtist(auth);
        List<CommissionOrder> artistOrders = orders.findAllByArtist_IdOrderByCreatedAtDesc(artist.getId());
        List<OrderPayment> artistPayments = payments.findAllByArtist_IdOrderByPaidAtDesc(artist.getId());
        Map<Long, BigDecimal> paidByOrder = new HashMap<>();
        for (OrderPayment payment : artistPayments)
            paidByOrder.merge(payment.getOrder().getId(), payment.getAmount(), BigDecimal::add);

        BigDecimal totalReceived = artistPayments.stream().map(OrderPayment::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        YearMonth currentMonth = YearMonth.now();
        BigDecimal monthReceived = artistPayments.stream()
            .filter(p -> YearMonth.from(p.getPaidAt().atZone(ZoneId.systemDefault())).equals(currentMonth))
            .map(OrderPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal outstanding = BigDecimal.ZERO;
        long ordersWithBalance = 0;
        List<OrderBalance> balances = new ArrayList<>();
        Map<String, BigDecimal> byType = new LinkedHashMap<>();
        for (CommissionOrder order : artistOrders) {
            BigDecimal paid = paidByOrder.getOrDefault(order.getId(), BigDecimal.ZERO);
            BigDecimal price = order.getAgreedPrice();
            BigDecimal balance = price == null ? BigDecimal.ZERO : price.subtract(paid).max(BigDecimal.ZERO);
            if (price != null && order.getStatus() != OrderStatus.CANCELLED && balance.signum() > 0) {
                outstanding = outstanding.add(balance);
                ordersWithBalance++;
            }
            if (paid.signum() > 0) byType.merge(order.getOrderType().name(), paid, BigDecimal::add);
            balances.add(new OrderBalance(order.getId(), order.getTitle(), order.getClient().getDisplayName(),
                order.getOrderType().name(), order.getStatus().name(), price, paid, balance));
        }

        List<MonthRevenue> monthly = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth month = currentMonth.minusMonths(i);
            BigDecimal received = artistPayments.stream()
                .filter(p -> YearMonth.from(p.getPaidAt().atZone(ZoneId.systemDefault())).equals(month))
                .map(OrderPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            monthly.add(new MonthRevenue(month.toString(), received));
        }
        List<TypeRevenue> typeRevenue = byType.entrySet().stream()
            .map(e -> new TypeRevenue(e.getKey(), e.getValue())).toList();
        List<PaymentResponse> recent = artistPayments.stream().limit(100).map(this::toResponse).toList();
        return new FinanceSummary(totalReceived, monthReceived, outstanding, ordersWithBalance,
            typeRevenue, monthly, recent, balances);
    }

    @GetMapping("/orders/{id}/payments")
    @Transactional(readOnly = true)
    public PaymentDetails orderPayments(@PathVariable Long id, Authentication auth) {
        AppUser artist = currentArtist(auth);
        CommissionOrder order = findOrder(id);
        ensureAssigned(artist, order);
        List<OrderPayment> rows = payments.findAllByOrder_IdOrderByPaidAtDesc(id);
        BigDecimal paid = rows.stream().map(OrderPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal price = order.getAgreedPrice();
        BigDecimal balance = price == null ? BigDecimal.ZERO : price.subtract(paid).max(BigDecimal.ZERO);
        return new PaymentDetails(price, paid, balance, rows.stream().map(this::toResponse).toList());
    }

    @PostMapping("/orders/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public PaymentDetails addPayment(@PathVariable Long id, @Valid @RequestBody AddPaymentRequest request,
                                     Authentication auth) {
        AppUser artist = currentArtist(auth);
        CommissionOrder order = findOrder(id);
        ensureAssigned(artist, order);
        if (order.getAgreedPrice() == null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Сначала укажите стоимость заказа через прайс-лист.");
        BigDecimal alreadyPaid = payments.findAllByOrder_IdOrderByPaidAtDesc(id).stream()
            .map(OrderPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = order.getAgreedPrice().subtract(alreadyPaid);
        if (request.amount().compareTo(remaining) > 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Сумма оплаты превышает оставшуюся задолженность: " + remaining.setScale(2, RoundingMode.HALF_UP));
        payments.save(new OrderPayment(order, artist, request.amount().setScale(2, RoundingMode.HALF_UP)));
        return orderPayments(id, auth);
    }

    private PaymentResponse toResponse(OrderPayment payment) {
        return new PaymentResponse(payment.getId(), payment.getOrder().getId(), payment.getOrder().getTitle(),
            payment.getOrder().getClient().getDisplayName(), payment.getAmount(), payment.getPaidAt());
    }

    private AppUser currentArtist(Authentication auth) {
        AppUser user = users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getRole() != UserRole.ARTIST) throw new AccessDeniedException("Only artists can access finance.");
        return user;
    }

    private CommissionOrder findOrder(Long id) {
        return orders.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }

    private void ensureAssigned(AppUser artist, CommissionOrder order) {
        if (order.getArtist() == null || !order.getArtist().getId().equals(artist.getId()))
            throw new AccessDeniedException("This order is assigned to another artist.");
    }
}
