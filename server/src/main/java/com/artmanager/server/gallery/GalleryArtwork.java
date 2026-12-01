package com.artmanager.server.gallery;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "gallery_artworks")
public class GalleryArtwork {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "artist_id", nullable = false)
    private AppUser artist;
    @Column(nullable = false, length = 120)
    private String title;
    @Column(length = 1000)
    private String description;
    @Column(nullable = false, length = 255)
    private String originalFilename;
    @Column(nullable = false, unique = true, length = 80)
    private String storedFilename;
    @Column(nullable = false, length = 100)
    private String contentType;
    @Column(nullable = false)
    private long sizeBytes;
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean publicVisible = true;
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean featured = false;
    @Column(nullable = false, columnDefinition = "integer default 0")
    private int displayOrder = 0;
    @Column(length = 40)
    private String category;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected GalleryArtwork() {}
    public GalleryArtwork(AppUser artist, String title, String description, String originalFilename,
                          String storedFilename, String contentType, long sizeBytes) {
        this.artist = artist; this.title = title; this.description = description;
        this.originalFilename = originalFilename; this.storedFilename = storedFilename;
        this.contentType = contentType; this.sizeBytes = sizeBytes;
    }
    @PrePersist void onCreate() { createdAt = Instant.now(); }
    public Long getId() { return id; }
    public AppUser getArtist() { return artist; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getOriginalFilename() { return originalFilename; }
    public String getStoredFilename() { return storedFilename; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isPublicVisible() { return publicVisible; }
    public boolean isFeatured() { return featured; }
    public int getDisplayOrder() { return displayOrder; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public void updatePresentation(boolean publicVisible, boolean featured, int displayOrder) {
        this.publicVisible = publicVisible;
        this.featured = featured;
        this.displayOrder = displayOrder;
    }
}
