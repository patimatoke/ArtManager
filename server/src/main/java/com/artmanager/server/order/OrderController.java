package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderRepository orders;
    private final UserRepository users;

    public OrderController(OrderRepository orders, UserRepository users) {
        this.orders = orders;
        this.users = users;
    }

    public record CreateOrderRequest(
        @NotBlank @Size(max = 120) String title,
        @NotNull OrderType orderType,
        @NotNull BackgroundType backgroundType,
        @NotBlank @Size(max = 4000) String description,
        @Size(max = 2000) String characterDetails
    ) {}

    public record UpdateStatusRequest(@NotNull OrderStatus status) {}

    public record OrderResponse(
        Long id, Long clientId, String clientName, String title,
        OrderType orderType, BackgroundType backgroundType,
        String description, String characterDetails, OrderStatus status,
        Instant createdAt, Instant updatedAt
    ) {
        static OrderResponse from(CommissionOrder order) {
            return new OrderResponse(
                order.getId(), order.getClient().getId(), order.getClient().getDisplayName(),
                order.getTitle(), order.getOrderType(), order.getBackgroundType(),
                order.getDescription(), order.getCharacterDetails(), order.getStatus(),
                order.getCreatedAt(), order.getUpdatedAt()
            );
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@Valid @RequestBody CreateOrderRequest request,
                                Authentication authentication) {
        AppUser client = currentUser(authentication);
        if (client.getRole() != UserRole.CLIENT) {
            throw new AccessDeniedException("Only client accounts can create orders.");
        }
        CommissionOrder order = new CommissionOrder(
            client, request.title().trim(), request.orderType(), request.backgroundType(),
            request.description().trim(),
            request.characterDetails() == null ? null : request.characterDetails().trim()
        );
        return OrderResponse.from(orders.save(order));
    }

    @GetMapping
    public List<OrderResponse> list(Authentication authentication) {
        AppUser user = currentUser(authentication);
        List<CommissionOrder> result = user.getRole() == UserRole.ARTIST
            ? orders.findAllByOrderByCreatedAtDesc()
            : orders.findAllByClient_EmailIgnoreCaseOrderByCreatedAtDesc(user.getEmail());
        return result.stream().map(OrderResponse::from).toList();
    }

    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable Long id, Authentication authentication) {
        AppUser user = currentUser(authentication);
        CommissionOrder order = findOrder(id);
        ensureCanView(user, order);
        return OrderResponse.from(order);
    }

    @PatchMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id,
                                      @Valid @RequestBody UpdateStatusRequest request,
                                      Authentication authentication) {
        AppUser user = currentUser(authentication);
        if (user.getRole() != UserRole.ARTIST) {
            throw new AccessDeniedException("Only the artist can change order status.");
        }
        CommissionOrder order = findOrder(id);
        order.setStatus(request.status());
        return OrderResponse.from(orders.save(order));
    }

    private AppUser currentUser(Authentication authentication) {
        return users.findByEmailIgnoreCase(authentication.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private CommissionOrder findOrder(Long id) {
        return orders.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }

    private void ensureCanView(AppUser user, CommissionOrder order) {
        if (user.getRole() != UserRole.ARTIST &&
            !order.getClient().getId().equals(user.getId())) {
            throw new AccessDeniedException("You cannot view this order.");
        }
    }
}