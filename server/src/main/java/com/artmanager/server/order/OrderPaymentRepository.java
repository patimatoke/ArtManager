package com.artmanager.server.order;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderPaymentRepository extends JpaRepository<OrderPayment, Long> {
    List<OrderPayment> findAllByArtist_IdOrderByPaidAtDesc(Long artistId);
    List<OrderPayment> findAllByOrder_IdOrderByPaidAtDesc(Long orderId);
}
