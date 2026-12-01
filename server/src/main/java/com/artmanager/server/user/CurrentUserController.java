package com.artmanager.server.user;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class CurrentUserController {
    private final UserRepository users;

    public CurrentUserController(UserRepository users) {
        this.users = users;
    }

    public record ProfileResponse(Long id, String displayName, String email, UserRole role) {}

    @GetMapping("/me")
    public ProfileResponse me(Authentication authentication) {
        AppUser user = users.findByEmailIgnoreCase(authentication.getName())
            .orElseThrow(() -> new IllegalStateException("Authenticated user no longer exists."));
        return new ProfileResponse(user.getId(), user.getDisplayName(), user.getEmail(), user.getRole());
    }
}