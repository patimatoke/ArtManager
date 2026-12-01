package com.artmanager.server.favorite;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "artist_favorites", uniqueConstraints = @UniqueConstraint(columnNames = {"client_id", "artist_id"}))
public class ArtistFavorite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private AppUser client;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "artist_id", nullable = false)
    private AppUser artist;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    protected ArtistFavorite() {}
    public ArtistFavorite(AppUser client, AppUser artist) { this.client = client; this.artist = artist; }
    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public Long getId() { return id; }
    public AppUser getArtist() { return artist; }
    public Instant getCreatedAt() { return createdAt; }
}
