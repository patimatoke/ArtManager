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
@RequestMapping("/api/orders/{orderId}/attachments")
public class OrderChatAttachmentController {
    private static final long MAX_SIZE=10L*1024*1024;
    private static final Set<String> ALLOWED_TYPES=Set.of("image/jpeg","image/png","image/webp","application/pdf");
    private final OrderRepository orders;
    private final UserRepository users;
    private final OrderChatAttachmentRepository attachments;
    private final Path storage;

    public OrderChatAttachmentController(OrderRepository orders, UserRepository users,
            OrderChatAttachmentRepository attachments, @Value("${app.upload.dir:./artmanager-uploads}") String uploadDir) {
        this.orders=orders; this.users=users; this.attachments=attachments;
        this.storage=Paths.get(uploadDir).toAbsolutePath().normalize().resolve("chat-attachments").normalize();
    }

    public record AttachmentResponse(Long id,String filename,String contentType,long sizeBytes,
                                     String uploadedBy,Instant createdAt,boolean canDelete) {
        static AttachmentResponse from(OrderChatAttachment a, AppUser viewer) {
            return new AttachmentResponse(a.getId(),a.getOriginalFilename(),a.getContentType(),
                a.getSizeBytes(),a.getUploadedBy().getDisplayName(),a.getCreatedAt(),
                a.getUploadedBy().getId().equals(viewer.getId()));
        }
    }

    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AttachmentResponse upload(@PathVariable Long orderId,@RequestParam("file") MultipartFile file,
                                     Authentication auth) throws IOException {
        AppUser user=authorize(orderId,auth);
        if(file.isEmpty() || file.getSize()>MAX_SIZE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"File must be between 1 byte and 10 MB.");
        String type=file.getContentType();
        if(type==null || !ALLOWED_TYPES.contains(type.toLowerCase()))
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"Only JPEG, PNG, WebP and PDF files are allowed.");
        String original=file.getOriginalFilename()==null?"attachment":Paths.get(file.getOriginalFilename()).getFileName().toString();
        if(original.length()>255) original=original.substring(original.length()-255);
        String extension=switch(type.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".pdf";
        };
        Files.createDirectories(storage);
        String stored=UUID.randomUUID()+extension;
        Path destination=storage.resolve(stored).normalize();
        if(!destination.startsWith(storage)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        file.transferTo(destination);
        try {
            return AttachmentResponse.from(attachments.save(new OrderChatAttachment(
                orders.findById(orderId).orElseThrow(),user,original,stored,type.toLowerCase(),file.getSize())),user);
        } catch(RuntimeException ex) { Files.deleteIfExists(destination); throw ex; }
    }

    @GetMapping
    public List<AttachmentResponse> list(@PathVariable Long orderId,Authentication auth) {
        authorize(orderId,auth);
        AppUser viewer=authorize(orderId,auth);
        return attachments.findAllByOrder_IdOrderByCreatedAtAsc(orderId).stream()
            .map(a->AttachmentResponse.from(a,viewer)).toList();
    }

    @GetMapping("/{attachmentId}/file")
    public ResponseEntity<Resource> download(@PathVariable Long orderId,@PathVariable Long attachmentId,
                                             Authentication auth) throws IOException {
        authorize(orderId,auth);
        OrderChatAttachment a=attachments.findByIdAndOrder_Id(attachmentId,orderId)
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        Path file=storage.resolve(a.getStoredFilename()).normalize();
        if(!file.startsWith(storage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Resource resource=new UrlResource(file.toUri());
        if(!resource.exists() || !resource.isReadable()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getContentType()))
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(a.getOriginalFilename()).build().toString())
            .body(resource);
    }

    @DeleteMapping("/{attachmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long orderId,@PathVariable Long attachmentId,Authentication auth) throws IOException {
        AppUser user=authorize(orderId,auth);
        OrderChatAttachment attachment=attachments.findByIdAndOrder_Id(attachmentId,orderId)
            .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(!attachment.getUploadedBy().getId().equals(user.getId()))
            throw new AccessDeniedException("Only the uploader can delete this attachment.");
        Path file=storage.resolve(attachment.getStoredFilename()).normalize();
        if(!file.startsWith(storage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        attachments.delete(attachment);
        Files.deleteIfExists(file);
    }

    private AppUser authorize(Long orderId,Authentication auth) {
        AppUser user=users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        CommissionOrder order=orders.findById(orderId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        if(user.getRole()==UserRole.ARTIST && (order.getArtist()==null || !order.getArtist().getId().equals(user.getId())))
            throw new AccessDeniedException("This order is assigned to another artist.");
        if(user.getRole()!=UserRole.ARTIST && !order.getClient().getId().equals(user.getId()))
            throw new AccessDeniedException("You cannot access this order.");
        return user;
    }
}
