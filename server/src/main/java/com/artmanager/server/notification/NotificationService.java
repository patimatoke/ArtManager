package com.artmanager.server.notification;

import com.artmanager.server.order.CommissionOrder;
import com.artmanager.server.order.OrderMessageType;
import com.artmanager.server.order.OrderStatus;
import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final UserRepository users;

    public NotificationService(NotificationRepository notifications, UserRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    @Transactional
    public void notifyNewOrder(CommissionOrder order) {
        String title = "Новый заказ";
        String body = order.getClient().getDisplayName() + " создал(а) заказ «" + order.getTitle() + "».";
        notifyArtists(order, "NEW_ORDER", title, body);
    }

    @Transactional
    public void notifyStatusChanged(CommissionOrder order, OrderStatus newStatus) {
        String body = "Статус заказа «" + order.getTitle() + "» изменён на " + newStatus + ".";
        notifications.save(new Notification(order.getClient(), order, "STATUS_CHANGED",
            "Изменился статус заказа", body));
    }

    @Transactional
    public void notifyNewMessage(CommissionOrder order, AppUser author, OrderMessageType messageType) {
        boolean revision = messageType == OrderMessageType.REVISION_REQUEST;
        String type = revision ? "REVISION_REQUEST" : "NEW_MESSAGE";
        String title = revision ? "Запрос на исправления" : "Новое сообщение";
        String body = author.getDisplayName() + (revision
            ? " отправил(а) запрос на исправления по заказу «"
            : " написал(а) по заказу «") + order.getTitle() + "».";
        if (author.getRole() == UserRole.CLIENT) {
            notifyArtists(order, type, title, body);
        } else {
            notifications.save(new Notification(order.getClient(), order, type, title, body));
        }
    }

    private void notifyArtists(CommissionOrder order, String type, String title, String body) {
        List<AppUser> artists = users.findAllByRole(UserRole.ARTIST);
        for (AppUser artist : artists) {
            notifications.save(new Notification(artist, order, type, title, body));
        }
    }
}
