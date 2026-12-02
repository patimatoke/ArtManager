package com.artmanager.server.auth;

import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import jakarta.mail.internet.MimeMessage;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordResetService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;
    private final String smtpHost;
    private final String fromAddress;

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository tokens,
            PasswordEncoder passwordEncoder, ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${SMTP_HOST:}") String smtpHost,
            @Value("${SMTP_FROM:no-reply@artmanager.local}") String fromAddress) {
        this.users = users;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.smtpHost = smtpHost;
        this.fromAddress = fromAddress;
    }

    @Transactional
    public void requestReset(String email) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Optional<AppUser> found = users.findByEmailIgnoreCase(normalizedEmail);
        if (found.isEmpty()) return;

        if (smtpHost.isBlank() || mailSender == null) {
            throw new IllegalStateException("Отправка писем ещё не настроена на сервере.");
        }

        AppUser user = found.get();
        LocalDateTime now = LocalDateTime.now();
        Optional<PasswordResetToken> previous = tokens.findTopByUserOrderByCreatedAtDesc(user);
        if (previous.isPresent() && previous.get().getCreatedAt().isAfter(now.minusSeconds(60))) {
            return;
        }

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        tokens.deleteAllByUser(user);

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(user.getEmail());
        message.setSubject("Восстановление пароля ArtManager");
        message.setText("Здравствуйте, " + user.getDisplayName() + "!\n\n"
            + "Ваш код для смены пароля ArtManager: " + code + "\n"
            + "Код действует 10 минут. Если вы не запрашивали смену пароля, просто проигнорируйте это письмо.");
        mailSender.send(message);

        tokens.save(new PasswordResetToken(user, passwordEncoder.encode(code), now, now.plusMinutes(10)));
    }

    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void confirmReset(String email, String code, String newPassword) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        AppUser user = users.findByEmailIgnoreCase(normalizedEmail)
            .orElseThrow(() -> new IllegalArgumentException("Неверный или просроченный код."));

        PasswordResetToken token = tokens.findTopByUserOrderByCreatedAtDesc(user)
            .orElseThrow(() -> new IllegalArgumentException("Неверный или просроченный код."));

        if (token.getAttempts() >= 5 || token.getExpiresAt().isBefore(LocalDateTime.now())) {
            tokens.deleteAllByUser(user);
            throw new IllegalArgumentException("Код истёк. Запросите новый код.");
        }

        if (!passwordEncoder.matches(code.trim(), token.getCodeHash())) {
            token.incrementAttempts();
            tokens.save(token);
            throw new IllegalArgumentException("Неверный или просроченный код.");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        users.save(user);
        tokens.deleteAllByUser(user);
    }
}
