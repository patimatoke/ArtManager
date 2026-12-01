package com.artmanager.server.auth;

import com.artmanager.server.security.JwtService;
import com.artmanager.server.user.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public record RegisterRequest(
        @NotBlank @Size(max = 80) String displayName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        UserRole role
    ) {}
    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record UserResponse(Long id, String displayName, String email, UserRole role) {}
    public record AuthResponse(String token, String tokenType, long expiresIn, UserResponse user) {}

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "Email already registered."));
        }
        UserRole role = request.role() == null ? UserRole.CLIENT : request.role();
        AppUser user = users.save(new AppUser(
            email,
            passwordEncoder.encode(request.password()),
            role,
            request.displayName().trim()
        ));
        return ResponseEntity.status(HttpStatus.CREATED).body(authResponse(user));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        return users.findByEmailIgnoreCase(request.email().trim())
            .filter(user -> passwordEncoder.matches(request.password(), user.getPasswordHash()))
            .<ResponseEntity<?>>map(user -> ResponseEntity.ok(authResponse(user)))
            .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid email or password.")));
    }

    private AuthResponse authResponse(AppUser user) {
        UserResponse safeUser = new UserResponse(
            user.getId(), user.getDisplayName(), user.getEmail(), user.getRole()
        );
        return new AuthResponse(
            jwtService.generateToken(user.getEmail(), user.getRole()),
            "Bearer",
            jwtService.getExpirationSeconds(),
            safeUser
        );
    }
}