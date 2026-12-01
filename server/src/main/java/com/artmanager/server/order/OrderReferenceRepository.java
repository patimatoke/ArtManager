package com.artmanager.server.order;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderReferenceRepository extends JpaRepository<OrderReference, Long> {
    List<OrderReference> findAllByOrder_IdOrderByCreatedAtAsc(Long orderId);
    Optional<OrderReference> findByIdAndOrder_Id(Long id, Long orderId);
}
