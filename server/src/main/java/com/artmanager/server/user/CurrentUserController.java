package com.artmanager.server.user;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/users")
public class CurrentUserController {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public CurrentUserController(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    public record ProfileResponse(Long id, String displayName, String email, UserRole role) {}
    public record UpdateProfileRequest(@NotBlank @Size(max = 80) String displayName) {}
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

    private AppUser currentUser(Authentication authentication) {
        return users.findByEmailIgnoreCase(authentication.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Authenticated user no longer exists."));
    }

    private ProfileResponse response(AppUser user) {
        return new ProfileResponse(user.getId(), user.getDisplayName(), user.getEmail(), user.getRole());
    }
}
