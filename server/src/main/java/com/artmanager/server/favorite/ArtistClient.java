package com.artmanager.server.favorite;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "artist_clients", uniqueConstraints = @UniqueConstraint(columnNames = {"artist_id", "client_id"}))
public class ArtistClient {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "artist_id", nullable = false)
    private AppUser artist;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private AppUser client;
    @Column(nullable = false)
    private Integer discountPercent = 0;
    private LocalDate startsAt;
    private LocalDate endsAt;
    @Column(nullable = false)
    private boolean active = true;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected ArtistClient() {}
    public ArtistClient(AppUser artist, AppUser client, Integer discountPercent, LocalDate startsAt, LocalDate endsAt) {
        this.artist=artist; this.client=client; update(discountPercent, startsAt, endsAt);
    }
    public void update(Integer discountPercent, LocalDate startsAt, LocalDate endsAt) {
        this.discountPercent=discountPercent; this.startsAt=startsAt; this.endsAt=endsAt; this.active=true;
    }
    @PrePersist void onCreate() { Instant now=Instant.now(); createdAt=now; updatedAt=now; }
    @PreUpdate void onUpdate() { updatedAt=Instant.now(); }
    public Long getId(){return id;}
    public AppUser getArtist(){return artist;}
    public AppUser getClient(){return client;}
    public Integer getDiscountPercent(){return discountPercent==null?0:discountPercent;}
    public LocalDate getStartsAt(){return startsAt;}
    public LocalDate getEndsAt(){return endsAt;}
    public boolean isActive(){return active;}
    public Instant getCreatedAt(){return createdAt;}
    public boolean isDiscountAvailable() {
        LocalDate today=LocalDate.now();
        return active && getDiscountPercent()>0 && (startsAt==null||!today.isBefore(startsAt)) && (endsAt==null||!today.isAfter(endsAt));
    }
    public void deactivate(){this.active=false;}
}