package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "order_status_history")
public class OrderStatusHistory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private CommissionOrder order;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "changed_by_id", nullable = false)
    private AppUser changedBy;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32)
    private OrderStatus previousStatus;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32)
    private OrderStatus newStatus;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderStatusHistory() {}
    public OrderStatusHistory(CommissionOrder order, AppUser changedBy,
                              OrderStatus previousStatus, OrderStatus newStatus) {
        this.order = order; this.changedBy = changedBy;
        this.previousStatus = previousStatus; this.newStatus = newStatus;
    }
    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public Long getId() { return id; }
    public AppUser getChangedBy() { return changedBy; }
    public OrderStatus getPreviousStatus() { return previousStatus; }
    public OrderStatus getNewStatus() { return newStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
