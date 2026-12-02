package com.artmanager.server.auth;

import com.artmanager.server.user.AppUser;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findTopByUserOrderByCreatedAtDesc(AppUser user);
    void deleteAllByUser(AppUser user);
}
