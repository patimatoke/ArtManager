package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.favorite.ArtistClient;
import com.artmanager.server.favorite.ArtistClientRepository;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import com.artmanager.server.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.math.RoundingMode;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderRepository orders;
    private final UserRepository users;
    private final OrderStatusHistoryRepository history;
    private final PriceItemRepository prices;
    private final NotificationService notifications;
    private final PromoCodeRepository coupons;
    private final PromoCodeRedemptionRepository redemptions;
    private final ArtistClientRepository artistClients;

    public OrderController(OrderRepository orders, UserRepository users, OrderStatusHistoryRepository history,
                           PriceItemRepository prices, NotificationService notifications, PromoCodeRepository coupons, PromoCodeRedemptionRepository redemptions, ArtistClientRepository artistClients) {
        this.orders = orders; this.users = users; this.history = history; this.prices = prices;
        this.notifications = notifications; this.coupons = coupons; this.redemptions = redemptions; this.artistClients = artistClients;
    }
    public record CreateOrderRequest(@NotBlank @Size(max = 120) String title,
        @NotNull OrderType orderType, @NotNull BackgroundType backgroundType,
        @NotBlank @Size(max = 4000) String description, @Size(max = 2000) String characterDetails, @NotNull Long artistId, Long priceItemId, @Size(max=32) String couponCode) {}
    public record UpdateStatusRequest(@NotNull OrderStatus status) {}
    public record UpdatePlanningRequest(java.time.LocalDate dueDate, @NotNull @Min(1) @Max(5) Integer priority) {}
    public record OrderResponse(Long id, Long clientId, String clientName, String title,
        OrderType orderType, BackgroundType backgroundType, String description,
        String characterDetails, OrderStatus status, BigDecimal agreedPrice, String priceTitle, Long artistId, String artistName,
        Instant createdAt, Instant updatedAt, java.time.LocalDate dueDate, Integer priority, String couponCode, Integer couponDiscountPercent, BigDecimal couponDiscountAmount, Integer personalDiscountPercent, BigDecimal personalDiscountAmount) {
        static OrderResponse from(CommissionOrder o) {
            return new OrderResponse(o.getId(), o.getClient().getId(), o.getClient().getDisplayName(),
                o.getTitle(), o.getOrderType(), o.getBackgroundType(), o.getDescription(),
                o.getCharacterDetails(), o.getStatus(), o.getAgreedPrice(), o.getPriceTitle(),
                o.getArtist() == null ? null : o.getArtist().getId(),
                o.getArtist() == null ? "Не назначен" : o.getArtist().getDisplayName(), o.getCreatedAt(), o.getUpdatedAt(), o.getDueDate(), o.getPriority(), o.getCouponCode(), o.getCouponDiscountPercent(), o.getCouponDiscountAmount(), o.getPersonalDiscountPercent(), o.getPersonalDiscountAmount());
        }
    }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public OrderResponse create(@Valid @RequestBody CreateOrderRequest request, Authentication auth) {
        AppUser client = currentUser(auth);
        if (client.getRole() != UserRole.CLIENT) throw new AccessDeniedException("Only clients can create orders.");
        AppUser artist = users.findById(request.artistId()).filter(u -> u.getRole() == UserRole.ARTIST)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected artist does not exist."));
        BigDecimal agreedPrice = null;
        String priceTitle = null;
        if (request.priceItemId() != null) {
            PriceItem item = prices.findByIdAndArtist_IdAndActiveTrue(request.priceItemId(), artist.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected price does not belong to this artist or is no longer available."));
            if (item.getOrderType() != request.orderType() || item.getBackgroundType() != request.backgroundType()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected price does not match the order options.");
            }
            agreedPrice = item.getEffectivePrice();
            priceTitle = item.getTitle();
        }
        PromoCode appliedCoupon = null;
        BigDecimal couponDiscount = BigDecimal.ZERO;
        Integer couponPercent = null;
        if (request.couponCode() != null && !request.couponCode().isBlank()) {
            String normalizedCode = PromoCode.normalize(request.couponCode());
            appliedCoupon = coupons.findByArtist_IdAndCodeIgnoreCase(artist.getId(), normalizedCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Промокод не найден у выбранного художника."));
            if (!appliedCoupon.isAvailable()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Срок действия промокода истёк или лимит использований исчерпан.");
            if (redemptions.existsByPromoCode_IdAndClient_Id(appliedCoupon.getId(), client.getId()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Вы уже использовали этот промокод.");
            if (agreedPrice == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Для промокода сначала выберите услугу из прайс-листа.");
            couponPercent = appliedCoupon.getDiscountPercent();
            BigDecimal discounted = agreedPrice.multiply(BigDecimal.valueOf(100 - couponPercent)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            couponDiscount = agreedPrice.subtract(discounted);
            agreedPrice = discounted;
        }
        ArtistClient regularClient = artistClients.findByArtist_IdAndClient_Id(artist.getId(), client.getId())
            .filter(ArtistClient::isDiscountAvailable).orElse(null);
        Integer personalPercent = null;
        BigDecimal personalDiscount = BigDecimal.ZERO;
        if (regularClient != null && agreedPrice != null && regularClient.getDiscountPercent() > (couponPercent == null ? 0 : couponPercent)) {
            personalPercent = regularClient.getDiscountPercent();
            BigDecimal discounted = agreedPrice.add(couponDiscount).multiply(BigDecimal.valueOf(100 - personalPercent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            personalDiscount = agreedPrice.add(couponDiscount).subtract(discounted);
            agreedPrice = discounted;
            appliedCoupon = null;
            couponPercent = null;
            couponDiscount = BigDecimal.ZERO;
        }
        CommissionOrder saved = orders.save(new CommissionOrder(client, artist, request.title().trim(),
            request.orderType(), request.backgroundType(), request.description().trim(),
            request.characterDetails() == null ? null : request.characterDetails().trim(), agreedPrice, priceTitle));
        if (personalPercent != null) saved.setPersonalDiscountDetails(personalPercent, personalDiscount);
        if (appliedCoupon != null) {
            appliedCoupon.recordUse(); coupons.save(appliedCoupon);
            saved.setCouponDetails(appliedCoupon.getCode(), couponPercent, couponDiscount);
            saved = orders.save(saved);
            redemptions.save(new PromoCodeRedemption(appliedCoupon, client, saved));
        }
        notifications.notifyNewOrder(saved);
        return OrderResponse.from(saved);
    }
    @GetMapping
    public List<OrderResponse> list(Authentication auth) {
        AppUser user = currentUser(auth);
        List<CommissionOrder> result = user.getRole() == UserRole.ARTIST
            ? orders.findAllByArtist_IdOrderByCreatedAtDesc(user.getId())
            : orders.findAllByClient_EmailIgnoreCaseOrderByCreatedAtDesc(user.getEmail());
        return result.stream().map(OrderResponse::from).toList();
    }
    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable Long id, Authentication auth) {
        AppUser user = currentUser(auth); CommissionOrder order = findOrder(id);
        ensureCanView(user, order); return OrderResponse.from(order);
    }
    @PatchMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request,
                                      Authentication auth) {
        AppUser user = currentUser(auth);
        if (user.getRole() != UserRole.ARTIST) throw new AccessDeniedException("Only artist can change status.");
        CommissionOrder order = findOrder(id);
        if (order.getArtist() == null || !order.getArtist().getId().equals(user.getId()))
            throw new AccessDeniedException("This order is assigned to another artist.");
        OrderStatus previous = order.getStatus();
        if (previous == request.status()) return OrderResponse.from(order);
        if (previous == OrderStatus.COMPLETED || previous == OrderStatus.CANCELLED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A closed order cannot be changed.");
        if (request.status() == OrderStatus.NEW)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An order cannot return to NEW.");
        order.setStatus(request.status());
        CommissionOrder saved = orders.save(order);
        history.save(new OrderStatusHistory(saved, user, previous, request.status()));
        notifications.notifyStatusChanged(saved, request.status());
        return OrderResponse.from(saved);
    }
    @PatchMapping("/{id}/planning")
    public OrderResponse updatePlanning(@PathVariable Long id, @Valid @RequestBody UpdatePlanningRequest request,
                                        Authentication auth) {
        AppUser user = currentUser(auth);
        if (user.getRole() != UserRole.ARTIST) throw new AccessDeniedException("Only artists can manage the work queue.");
        CommissionOrder order = findOrder(id);
        if (order.getArtist() == null || !order.getArtist().getId().equals(user.getId()))
            throw new AccessDeniedException("This order is assigned to another artist.");
        if (order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A closed order cannot be planned.");
        order.setDueDate(request.dueDate());
        order.setPriority(request.priority());
        return OrderResponse.from(orders.save(order));
    }
    private AppUser currentUser(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
    private CommissionOrder findOrder(Long id) {
        return orders.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }
    private void ensureCanView(AppUser user, CommissionOrder order) {
        if (user.getRole() == UserRole.ARTIST && (order.getArtist() == null || !order.getArtist().getId().equals(user.getId())))
            throw new AccessDeniedException("This order is assigned to another artist.");
        if (user.getRole() != UserRole.ARTIST && !order.getClient().getId().equals(user.getId()))
            throw new AccessDeniedException("You cannot view this order.");
    }
}
