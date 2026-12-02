package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "order_messages")
public class OrderMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private CommissionOrder order;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private AppUser author;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private OrderMessageType type;
    @Column(nullable = false, length = 3000)
    private String body;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    private Instant editedAt;

    protected OrderMessage() {}
    public OrderMessage(CommissionOrder order, AppUser author, OrderMessageType type, String body) {
        this.order = order; this.author = author; this.type = type; this.body = body;
    }
    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public Long getId() { return id; }
    public CommissionOrder getOrder() { return order; }
    public AppUser getAuthor() { return author; }
    public OrderMessageType getType() { return type; }
    public String getBody() { return body; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getEditedAt() { return editedAt; }
    public void edit(String body) { this.body=body; this.editedAt=Instant.now(); }
}
