package com.artmanager.server.notification;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findAllByRecipient_IdOrderByCreatedAtDesc(Long recipientId);
    List<Notification> findAllByRecipient_IdAndReadFalse(Long recipientId);
    long countByRecipient_IdAndReadFalse(Long recipientId);
    Optional<Notification> findByIdAndRecipient_Id(Long id, Long recipientId);
}
