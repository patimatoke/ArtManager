package com.artmanager.server.user;

import com.artmanager.server.gallery.GalleryArtwork;
import com.artmanager.server.gallery.GalleryArtworkRepository;
import com.artmanager.server.review.ArtistReview;
import com.artmanager.server.review.ArtistReviewRepository;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/artists")
public class PublicArtistController {
    private final UserRepository users;
    private final GalleryArtworkRepository artworks;
    private final ArtistReviewRepository reviews;
    private final Path uploadStorage;
    private final Path avatarStorage;
    private final Path coverStorage;

    public PublicArtistController(UserRepository users, GalleryArtworkRepository artworks, ArtistReviewRepository reviews,
            @Value("${app.upload.dir:./artmanager-uploads}") String uploadDir) {
        this.users = users; this.artworks = artworks; this.reviews = reviews;
        this.uploadStorage = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.avatarStorage = uploadStorage.resolve("avatars").normalize();
        this.coverStorage = uploadStorage.resolve("covers").normalize();
    }
    public record ArtistCard(Long id, String displayName, String bio, boolean avatarAvailable, double averageRating, long reviewCount, String specialization, String tagline, String accentColor) {}
    public record ArtistArtwork(Long id, String title, String description, String filename,
            String contentType, java.time.Instant createdAt, boolean featured, int displayOrder, String category) {}
    public record ArtistProfile(Long id, String displayName, String bio, String contactInfo,
            boolean avatarAvailable, List<ArtistArtwork> gallery, double averageRating, long reviewCount,
            String specialization, String tagline, String accentColor, boolean coverAvailable) {}
    public record ArtistReviewView(Long id, String clientName, String orderTitle, Integer rating,
            String comment, java.time.Instant createdAt) {}

    @GetMapping
    public List<ArtistCard> list() {
        return users.findAllByRole(UserRole.ARTIST).stream()
            .map(a -> {
                List<ArtistReview> rows = reviews.findAllByArtist_IdOrderByCreatedAtDesc(a.getId());
                double average = rows.isEmpty() ? 0.0 : rows.stream()
                    .mapToInt(ArtistReview::getRating).average().orElse(0.0);
                return new ArtistCard(a.getId(), a.getDisplayName(), a.getBio(),
                    a.getAvatarStoredFilename() != null, average, rows.size(), a.getSpecialization(), a.getTagline(), a.getAccentColor());
            }).toList();
    }
    @GetMapping("/{id}")
    public ArtistProfile profile(@PathVariable Long id) {
        AppUser a = artist(id);
        List<ArtistArtwork> gallery = artworks.findAllByArtist_IdAndPublicVisibleTrueOrderByFeaturedDescDisplayOrderAscCreatedAtDesc(id).stream()
            .map(w -> new ArtistArtwork(w.getId(), w.getTitle(), w.getDescription(),
                w.getOriginalFilename(), w.getContentType(), w.getCreatedAt(), w.isFeatured(), w.getDisplayOrder(), w.getCategory())).toList();
        List<ArtistReview> rows = reviews.findAllByArtist_IdOrderByCreatedAtDesc(id);
        double average = rows.isEmpty() ? 0.0 : rows.stream()
            .mapToInt(ArtistReview::getRating).average().orElse(0.0);
        return new ArtistProfile(a.getId(), a.getDisplayName(), a.getBio(), a.getContactInfo(),
            a.getAvatarStoredFilename() != null, gallery, average, rows.size(), a.getSpecialization(), a.getTagline(), a.getAccentColor(), a.getCoverStoredFilename() != null);
    }

    @GetMapping("/{id}/reviews")
    public List<ArtistReviewView> artistReviews(@PathVariable Long id) {
        artist(id);
        return reviews.findAllByArtist_IdOrderByCreatedAtDesc(id).stream()
            .map(r -> new ArtistReviewView(r.getId(), r.getClient().getDisplayName(),
                r.getOrder().getTitle(), r.getRating(), r.getComment(), r.getCreatedAt())).toList();
    }

    @GetMapping("/{id}/avatar")
    public ResponseEntity<Resource> avatar(@PathVariable Long id) throws IOException {
        AppUser a = artist(id);
        if (a.getAvatarStoredFilename() == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path path = avatarStorage.resolve(a.getAvatarStoredFilename()).normalize();
        if (!path.startsWith(avatarStorage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getAvatarContentType()))
            .cacheControl(CacheControl.noStore()).body(resource);
    }

    @GetMapping("/{id}/cover")
    public ResponseEntity<Resource> cover(@PathVariable Long id) throws IOException {
        AppUser a = artist(id);
        if (a.getCoverStoredFilename() == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path path = coverStorage.resolve(a.getCoverStoredFilename()).normalize();
        if (!path.startsWith(coverStorage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getCoverContentType()))
            .cacheControl(CacheControl.noStore()).body(resource);
    }

    @GetMapping("/{id}/gallery/{artworkId}/file")
    public ResponseEntity<Resource> artworkFile(@PathVariable Long id, @PathVariable Long artworkId)
            throws IOException {
        artist(id);
        GalleryArtwork w = artworks.findByIdAndArtist_Id(artworkId, id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!w.isPublicVisible()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path path = uploadStorage.resolve(w.getStoredFilename()).normalize();
        if (!path.startsWith(uploadStorage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(w.getContentType()))
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.inline().filename(w.getOriginalFilename()).build().toString()).body(resource);
    }
    private AppUser artist(Long id) {
        AppUser a = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (a.getRole() != UserRole.ARTIST) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return a;
    }
}
