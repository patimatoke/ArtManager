package com.artmanager.server.order;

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
@RequestMapping("/api/orders/{orderId}/references")
public class OrderReferenceController {
    private static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private final OrderRepository orders;
    private final UserRepository users;
    private final OrderReferenceRepository references;
    private final Path storage;

    public OrderReferenceController(OrderRepository orders, UserRepository users,
            OrderReferenceRepository references, @Value("${app.upload.dir:./artmanager-uploads}") String uploadDir) {
        this.orders = orders; this.users = users; this.references = references;
        this.storage = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public record ReferenceResponse(Long id, String filename, String contentType,
                                    long sizeBytes, String uploadedBy, Instant createdAt) {
        static ReferenceResponse from(OrderReference r) {
            return new ReferenceResponse(r.getId(), r.getOriginalFilename(), r.getContentType(),
                r.getSizeBytes(), r.getUploadedBy().getDisplayName(), r.getCreatedAt());
        }
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ReferenceResponse upload(@PathVariable Long orderId, @RequestParam("file") MultipartFile file,
                                    Authentication auth) throws IOException {
        AppUser user = authorize(orderId, auth);
        if (file.isEmpty() || file.getSize() > MAX_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image must be between 1 byte and 10 MB.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only JPEG, PNG and WebP images are allowed.");
        }
        String original = file.getOriginalFilename() == null ? "reference" :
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
            return ReferenceResponse.from(references.save(new OrderReference(
                findOrder(orderId), user, original, stored, contentType.toLowerCase(), file.getSize())));
        } catch (RuntimeException ex) {
            Files.deleteIfExists(destination);
            throw ex;
        }
    }

    @GetMapping
    public List<ReferenceResponse> list(@PathVariable Long orderId, Authentication auth) {
        authorize(orderId, auth);
        return references.findAllByOrder_IdOrderByCreatedAtAsc(orderId).stream()
            .map(ReferenceResponse::from).toList();
    }

    @GetMapping("/{referenceId}/file")
    public ResponseEntity<Resource> download(@PathVariable Long orderId, @PathVariable Long referenceId,
                                             Authentication auth) throws IOException {
        authorize(orderId, auth);
        OrderReference reference = references.findByIdAndOrder_Id(referenceId, orderId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Path file = storage.resolve(reference.getStoredFilename()).normalize();
        if (!file.startsWith(storage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Resource resource = new UrlResource(file.toUri());
        if (!resource.exists() || !resource.isReadable()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(reference.getContentType()))
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.inline().filename(reference.getOriginalFilename()).build().toString())
            .body(resource);
    }

    private AppUser authorize(Long orderId, Authentication auth) {
        AppUser user = users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        CommissionOrder order = findOrder(orderId);
        if (user.getRole() == UserRole.ARTIST && (order.getArtist() == null || !order.getArtist().getId().equals(user.getId()))) {
            throw new AccessDeniedException("This order is assigned to another artist.");
        }
        if (user.getRole() != UserRole.ARTIST && !order.getClient().getId().equals(user.getId())) {
            throw new AccessDeniedException("You cannot access this order.");
        }
        return user;
    }
    private CommissionOrder findOrder(Long id) {
        return orders.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }
}
