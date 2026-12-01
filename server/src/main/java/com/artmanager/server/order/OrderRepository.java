package com.artmanager.server.order;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<CommissionOrder, Long> {
    List<CommissionOrder> findAllByOrderByCreatedAtDesc();
    List<CommissionOrder> findAllByArtist_IdOrderByCreatedAtDesc(Long artistId);
    List<CommissionOrder> findAllByClient_EmailIgnoreCaseOrderByCreatedAtDesc(String email);
}