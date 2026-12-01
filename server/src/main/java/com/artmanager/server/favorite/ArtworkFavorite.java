package com.artmanager.server.favorite;

import com.artmanager.server.gallery.GalleryArtwork;
import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "artwork_favorites", uniqueConstraints = @UniqueConstraint(columnNames = {"client_id", "artwork_id"}))
public class ArtworkFavorite {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private AppUser client;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "artwork_id", nullable = false)
    private GalleryArtwork artwork;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    protected ArtworkFavorite() {}
    public ArtworkFavorite(AppUser client, GalleryArtwork artwork) { this.client = client; this.artwork = artwork; }
    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public Long getId() { return id; }
    public GalleryArtwork getArtwork() { return artwork; }
    public Instant getCreatedAt() { return createdAt; }
}
