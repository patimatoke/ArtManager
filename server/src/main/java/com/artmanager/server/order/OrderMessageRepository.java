package com.artmanager.server.order;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderMessageRepository extends JpaRepository<OrderMessage, Long> {
    List<OrderMessage> findAllByOrder_IdOrderByCreatedAtAsc(Long orderId);
}
