package com.artmanager.server.gallery;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/gallery")
public class GalleryController {
    private static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private final GalleryArtworkRepository artworks;
    private final UserRepository users;
    private final Path storage;

    public GalleryController(GalleryArtworkRepository artworks, UserRepository users,
            @Value("${app.upload.dir:./artmanager-uploads}") String uploadDir) {
        this.artworks = artworks; this.users = users;
        this.storage = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public record ArtworkResponse(Long id, String title, String description, String filename,
            String contentType, long sizeBytes, String artistName, Instant createdAt,
            boolean publicVisible, boolean featured, int displayOrder, String category) {
        static ArtworkResponse from(GalleryArtwork a) {
            return new ArtworkResponse(a.getId(), a.getTitle(), a.getDescription(), a.getOriginalFilename(),
                a.getContentType(), a.getSizeBytes(), a.getArtist().getDisplayName(), a.getCreatedAt(),
                a.isPublicVisible(), a.isFeatured(), a.getDisplayOrder(), a.getCategory());
        }
    }
    public record PresentationRequest(boolean publicVisible, boolean featured, int displayOrder, String category) {
    }

    @GetMapping
    public List<ArtworkResponse> list(Authentication auth) {
        AppUser viewer = currentUser(auth);
        List<GalleryArtwork> rows = viewer.getRole() == UserRole.ARTIST
            ? artworks.findAllByArtist_IdOrderByCreatedAtDesc(viewer.getId())
            : artworks.findAllByOrderByCreatedAtDesc().stream().filter(GalleryArtwork::isPublicVisible).toList();
        return rows.stream().map(ArtworkResponse::from).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ArtworkResponse upload(@RequestParam("file") MultipartFile file,
            @RequestParam("title") String title,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "category", required = false) String category, Authentication auth) throws IOException {
        AppUser artist = currentUser(auth);
        if (artist.getRole() != UserRole.ARTIST) throw new AccessDeniedException("Only artists can publish gallery artworks.");
        if (title == null || title.isBlank() || title.trim().length() > 120)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title must contain 1 to 120 characters.");
        if (file.isEmpty() || file.getSize() > MAX_SIZE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image must be between 1 byte and 10 MB.");
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType.toLowerCase()))
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only JPEG, PNG and WebP images are allowed.");
        String original = file.getOriginalFilename() == null ? "artwork" :
            Paths.get(file.getOriginalFilename()).getFileName().toString();
        if (original.length() > 255) original = original.substring(original.length() - 255);
        String extension = switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            default -> ".webp";
        };
        Files.createDirectories(storage);
        String stored = UUID.randomUUID() + extension;
        Path destination = storage.resolve(stored).normalize();
        if (!destination.startsWith(storage)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        file.transferTo(destination);
        try {
            String cleanDescription = description == null || description.isBlank() ? null : description.trim();
            if (cleanDescription != null && cleanDescription.length() > 1000)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Description is too long.");
            GalleryArtwork artwork = new GalleryArtwork(artist, title.trim(),
                cleanDescription, original, stored, contentType.toLowerCase(), file.getSize());
            artwork.setCategory(cleanCategory(category));
            return ArtworkResponse.from(artworks.save(artwork));
        } catch (RuntimeException ex) {
            Files.deleteIfExists(destination);
            throw ex;
        }
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> file(@PathVariable Long id, Authentication auth) throws IOException {
        currentUser(auth);
        AppUser viewer = currentUser(auth);
        GalleryArtwork artwork = artworks.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!artwork.isPublicVisible() && !artwork.getArtist().getId().equals(viewer.getId()))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path path = storage.resolve(artwork.getStoredFilename()).normalize();
        if (!path.startsWith(storage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(artwork.getContentType()))
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.inline().filename(artwork.getOriginalFilename()).build().toString())
            .body(resource);
    }

    @PatchMapping("/{id}/presentation")
    public ArtworkResponse updatePresentation(@PathVariable Long id, @RequestBody PresentationRequest request,
            Authentication auth) {
        AppUser artist = currentUser(auth);
        if (artist.getRole() != UserRole.ARTIST) throw new AccessDeniedException("Only artists can edit portfolio presentation.");
        if (request.displayOrder() < 0 || request.displayOrder() > 10000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display order must be between 0 and 10000.");
        GalleryArtwork artwork = artworks.findByIdAndArtist_Id(id, artist.getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        artwork.updatePresentation(request.publicVisible(), request.featured(), request.displayOrder());
        artwork.setCategory(cleanCategory(request.category()));
        return ArtworkResponse.from(artworks.save(artwork));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) throws IOException {
        AppUser artist = currentUser(auth);
        if (artist.getRole() != UserRole.ARTIST) throw new AccessDeniedException("Only artists can remove gallery artworks.");
        GalleryArtwork artwork = artworks.findByIdAndArtist_Id(id, artist.getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Path path = storage.resolve(artwork.getStoredFilename()).normalize();
        artworks.delete(artwork);
        if (path.startsWith(storage)) Files.deleteIfExists(path);
    }

    private String cleanCategory(String category) {
        if (category == null || category.isBlank()) return null;
        String value = category.trim();
        if (!Set.of("Персонажи", "Портреты", "Фэнтези", "Чиби", "Фоны", "Другое").contains(value))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported portfolio category.");
        return value;
    }

    private AppUser currentUser(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
