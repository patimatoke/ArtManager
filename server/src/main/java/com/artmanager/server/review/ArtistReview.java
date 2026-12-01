package com.artmanager.server.review;

import com.artmanager.server.order.CommissionOrder;
import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "artist_reviews", uniqueConstraints = @UniqueConstraint(name = "uk_review_order", columnNames = "order_id"),
    indexes = @Index(name = "idx_review_artist_created", columnList = "artist_id, created_at"))
public class ArtistReview {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private CommissionOrder order;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "artist_id", nullable = false)
    private AppUser artist;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private AppUser client;
    @Column(nullable = false)
    private Integer rating;
    @Column(length = 1500)
    private String comment;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    protected ArtistReview() {}
    public ArtistReview(CommissionOrder order, AppUser artist, AppUser client, Integer rating, String comment) {
        this.order=order; this.artist=artist; this.client=client; this.rating=rating; this.comment=comment;
    }
    @PrePersist void onCreate() { createdAt=Instant.now(); }
    public Long getId(){return id;}
    public CommissionOrder getOrder(){return order;}
    public AppUser getArtist(){return artist;}
    public AppUser getClient(){return client;}
    public Integer getRating(){return rating;}
    public String getComment(){return comment;}
    public Instant getCreatedAt(){return createdAt;}
}
