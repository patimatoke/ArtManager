package com.artmanager.server.user;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.file.*;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/users")
public class CurrentUserController {
    private static final long MAX_AVATAR_SIZE = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_AVATAR_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final Path avatarStorage;

    public CurrentUserController(UserRepository users, PasswordEncoder passwordEncoder,
            @Value("${app.upload.dir:./artmanager-uploads}") String uploadDir) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.avatarStorage = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("avatars");
    }

    public record ProfileResponse(Long id, String displayName, String email, UserRole role,
            String bio, String contactInfo, boolean avatarAvailable) {}
    public record UpdateProfileRequest(
        @NotBlank @Size(max = 80) String displayName,
        @Size(max = 1000) String bio,
        @Size(max = 200) String contactInfo
    ) {}
    public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {}

    @GetMapping("/me")
    public ProfileResponse me(Authentication authentication) {
        return response(currentUser(authentication));
    }

    @PatchMapping("/me/profile")
    public ProfileResponse updateProfile(Authentication authentication,
                                          @Valid @RequestBody UpdateProfileRequest request) {
        AppUser user = currentUser(authentication);
        user.setDisplayName(request.displayName().trim());
        user.setBio(cleanOptional(request.bio()));
        user.setContactInfo(cleanOptional(request.contactInfo()));
        return response(users.save(user));
    }

    @PatchMapping("/me/password")
    public void changePassword(Authentication authentication,
                               @Valid @RequestBody ChangePasswordRequest request) {
        AppUser user = currentUser(authentication);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        users.save(user);
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileResponse uploadAvatar(@RequestParam("file") MultipartFile file,
                                        Authentication authentication) throws IOException {
        AppUser user = currentUser(authentication);
        if (file.isEmpty() || file.getSize() > MAX_AVATAR_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Avatar must be between 1 byte and 5 MB.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_AVATAR_TYPES.contains(contentType.toLowerCase())) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Only JPEG, PNG and WebP avatars are allowed.");
        }
        String extension = switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            default -> ".webp";
        };
        Files.createDirectories(avatarStorage);
        String stored = UUID.randomUUID() + extension;
        Path destination = avatarStorage.resolve(stored).normalize();
        if (!destination.startsWith(avatarStorage)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        file.transferTo(destination);
        String previous = user.getAvatarStoredFilename();
        try {
            user.setAvatarStoredFilename(stored);
            user.setAvatarContentType(contentType.toLowerCase());
            users.save(user);
        } catch (RuntimeException ex) {
            Files.deleteIfExists(destination);
            throw ex;
        }
        deleteAvatarFile(previous);
        return response(user);
    }

    @GetMapping("/me/avatar")
    public ResponseEntity<Resource> avatar(Authentication authentication) throws IOException {
        AppUser user = currentUser(authentication);
        if (user.getAvatarStoredFilename() == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Path path = avatarStorage.resolve(user.getAvatarStoredFilename()).normalize();
        if (!path.startsWith(avatarStorage)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(user.getAvatarContentType()))
            .cacheControl(CacheControl.noStore())
            .body(resource);
    }

    @DeleteMapping("/me/avatar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAvatar(Authentication authentication) throws IOException {
        AppUser user = currentUser(authentication);
        String previous = user.getAvatarStoredFilename();
        user.setAvatarStoredFilename(null);
        user.setAvatarContentType(null);
        users.save(user);
        deleteAvatarFile(previous);
    }

    private void deleteAvatarFile(String filename) throws IOException {
        if (filename == null) return;
        Path path = avatarStorage.resolve(filename).normalize();
        if (path.startsWith(avatarStorage)) Files.deleteIfExists(path);
    }

    private AppUser currentUser(Authentication authentication) {
        return users.findByEmailIgnoreCase(authentication.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Authenticated user no longer exists."));
    }

    private String cleanOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ProfileResponse response(AppUser user) {
        return new ProfileResponse(user.getId(), user.getDisplayName(), user.getEmail(), user.getRole(),
            user.getBio(), user.getContactInfo(), user.getAvatarStoredFilename() != null);
    }
}
