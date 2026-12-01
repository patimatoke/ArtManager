package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "order_payments")
public class OrderPayment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private CommissionOrder order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "artist_id", nullable = false)
    private AppUser artist;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false)
    private Instant paidAt;

    protected OrderPayment() {}

    public OrderPayment(CommissionOrder order, AppUser artist, BigDecimal amount) {
        this.order = order;
        this.artist = artist;
        this.amount = amount;
    }

    @PrePersist
    void onCreate() { paidAt = Instant.now(); }

    public Long getId() { return id; }
    public CommissionOrder getOrder() { return order; }
    public AppUser getArtist() { return artist; }
    public BigDecimal getAmount() { return amount; }
    public Instant getPaidAt() { return paidAt; }
}
