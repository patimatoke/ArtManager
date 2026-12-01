package com.artmanager.server.order;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderChatAttachmentRepository extends JpaRepository<OrderChatAttachment, Long> {
    List<OrderChatAttachment> findAllByOrder_IdOrderByCreatedAtAsc(Long orderId);
    Optional<OrderChatAttachment> findByIdAndOrder_Id(Long id, Long orderId);
}
