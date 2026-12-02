package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import com.artmanager.server.notification.NotificationService;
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
@RequestMapping("/api/orders/{orderId}")
public class OrderCollaborationController {
    private final OrderRepository orders;
    private final UserRepository users;
    private final OrderMessageRepository messages;
    private final OrderStatusHistoryRepository history;
    private final NotificationService notifications;

    public OrderCollaborationController(OrderRepository orders, UserRepository users,
            OrderMessageRepository messages, OrderStatusHistoryRepository history,
            NotificationService notifications) {
        this.orders = orders; this.users = users; this.messages = messages; this.history = history;
        this.notifications = notifications;
    }

    public record CreateMessageRequest(@NotNull OrderMessageType type,
                                       @NotBlank @Size(max = 3000) String body) {}
    public record EditMessageRequest(@NotBlank @Size(max = 3000) String body) {}
    public record MessageResponse(Long id, Long authorId, String authorName, UserRole authorRole,
                                  OrderMessageType type, String body, Instant createdAt, Instant editedAt) {
        static MessageResponse from(OrderMessage m) {
            return new MessageResponse(m.getId(), m.getAuthor().getId(),
                m.getAuthor().getDisplayName(), m.getAuthor().getRole(),
                m.getType(), m.getBody(), m.getCreatedAt(), m.getEditedAt());
        }
    }
    public record StatusHistoryResponse(Long id, String changedBy, OrderStatus previousStatus,
                                        OrderStatus newStatus, Instant createdAt) {
        static StatusHistoryResponse from(OrderStatusHistory h) {
            return new StatusHistoryResponse(h.getId(), h.getChangedBy().getDisplayName(),
                h.getPreviousStatus(), h.getNewStatus(), h.getCreatedAt());
        }
    }

    @GetMapping("/messages")
    public List<MessageResponse> listMessages(@PathVariable Long orderId, Authentication auth) {
        authorize(orderId, auth);
        return messages.findAllByOrder_IdOrderByCreatedAtAsc(orderId).stream()
            .map(MessageResponse::from).toList();
    }

    @PostMapping("/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageResponse addMessage(@PathVariable Long orderId,
            @Valid @RequestBody CreateMessageRequest request, Authentication auth) {
        AppUser user = authorize(orderId, auth);
        if (request.type() == OrderMessageType.REVISION_REQUEST && user.getRole() != UserRole.CLIENT) {
            throw new AccessDeniedException("Only the client can request revisions.");
        }
        CommissionOrder order = findOrder(orderId);
        OrderMessage saved = messages.save(new OrderMessage(order, user,
            request.type(), request.body().trim()));
        notifications.notifyNewMessage(order, user, request.type());
        return MessageResponse.from(saved);
    }

    @PatchMapping("/messages/{messageId}")
    public MessageResponse editMessage(@PathVariable Long orderId,@PathVariable Long messageId,
            @Valid @RequestBody EditMessageRequest request,Authentication auth) {
        AppUser user=authorize(orderId,auth);
        OrderMessage message=messages.findById(messageId).filter(m->m.getOrder().getId().equals(orderId))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Message not found."));
        if(!message.getAuthor().getId().equals(user.getId())) throw new AccessDeniedException("Only the author can edit this message.");
        message.edit(request.body().trim());
        return MessageResponse.from(messages.save(message));
    }

    @DeleteMapping("/messages/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMessage(@PathVariable Long orderId,@PathVariable Long messageId,Authentication auth) {
        AppUser user=authorize(orderId,auth);
        OrderMessage message=messages.findById(messageId).filter(m->m.getOrder().getId().equals(orderId))
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Message not found."));
        if(!message.getAuthor().getId().equals(user.getId())) throw new AccessDeniedException("Only the author can delete this message.");
        messages.delete(message);
    }

    @GetMapping("/history")
    public List<StatusHistoryResponse> statusHistory(@PathVariable Long orderId, Authentication auth) {
        authorize(orderId, auth);
        return history.findAllByOrder_IdOrderByCreatedAtAsc(orderId).stream()
            .map(StatusHistoryResponse::from).toList();
    }

    private AppUser authorize(Long orderId, Authentication auth) {
        AppUser user = users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        CommissionOrder order = findOrder(orderId);
        if (user.getRole() == UserRole.ARTIST && (order.getArtist() == null || !order.getArtist().getId().equals(user.getId()))) {
            throw new AccessDeniedException("This order is assigned to another artist.");
        }
        if (user.getRole() != UserRole.ARTIST && !order.getClient().getId().equals(user.getId())) {
            throw new AccessDeniedException("You cannot access this order.");
        }
        return user;
    }
    private CommissionOrder findOrder(Long id) {
        return orders.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }
}
