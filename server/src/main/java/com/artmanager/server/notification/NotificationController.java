package com.artmanager.server.notification;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationRepository notifications;
    private final UserRepository users;

    public NotificationController(NotificationRepository notifications, UserRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    public record NotificationResponse(Long id, Long orderId, String type, String title,
                                       String body, boolean read, Instant createdAt) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getOrder().getId(), n.getType(),
                n.getTitle(), n.getBody(), n.isRead(), n.getCreatedAt());
        }
    }
    public record UnreadCountResponse(long count) {}

    @GetMapping
    public List<NotificationResponse> list(Authentication auth) {
        AppUser user = currentUser(auth);
        return notifications.findAllByRecipient_IdOrderByCreatedAtDesc(user.getId())
            .stream().map(NotificationResponse::from).toList();
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount(Authentication auth) {
        AppUser user = currentUser(auth);
        return new UnreadCountResponse(notifications.countByRecipient_IdAndReadFalse(user.getId()));
    }

    @PatchMapping("/{id}/read")
    public NotificationResponse markRead(@PathVariable Long id, Authentication auth) {
        AppUser user = currentUser(auth);
        Notification notification = notifications.findByIdAndRecipient_Id(id, user.getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found."));
        notification.setRead(true);
        return NotificationResponse.from(notifications.save(notification));
    }

    @PostMapping("/read-all")
    public Map<String, Integer> markAllRead(Authentication auth) {
        AppUser user = currentUser(auth);
        List<Notification> unread = notifications.findAllByRecipient_IdAndReadFalse(user.getId());
        unread.forEach(item -> item.setRead(true));
        notifications.saveAll(unread);
        return Map.of("updated", unread.size());
    }

    private AppUser currentUser(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
