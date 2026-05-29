package com.patienttracker.auth.service;

import com.patienttracker.auth.domain.PasswordResetToken;
import com.patienttracker.auth.domain.UserAccount;
import com.patienttracker.auth.repository.PasswordResetTokenRepository;
import com.patienttracker.auth.repository.UserRepository;
import com.patienttracker.auth.security.TokenHash;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Forgot-password flow. {@link #initiateReset} issues a random single-use token (stored hashed,
 * valid 15 minutes) and emails the raw value to the user; {@link #resetPassword} validates that
 * token — rejecting used or expired ones — then sets the new password and burns the token.
 */
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserRepository users;
    private final PasswordResetTokenRepository resetRepo;
    private final TokenHash tokenHash;
    private final JavaMailSender mailSender;
    private final PasswordEncoder passwordEncoder;

    public void initiateReset(String email) {
        UserAccount user = users.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        String rawToken = UUID.randomUUID().toString();
        resetRepo.save(PasswordResetToken.builder()
                .user(user)
                .tokenHash(tokenHash.hash(rawToken))
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .build());

        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setTo(email);
        msg.setSubject("Password Reset Request");
        msg.setText("Your password reset token (valid 15 min): " + rawToken);
        mailSender.send(msg);
    }

    public void resetPassword(String rawToken, String newPassword) {
        String hash = tokenHash.hash(rawToken);
        PasswordResetToken prt = resetRepo.findByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired token"));

        if (prt.isUsed() || prt.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token has expired or already been used");
        }

        UserAccount user = prt.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(LocalDateTime.now());
        users.save(user);

        prt.setUsed(true);
        resetRepo.save(prt);
    }
}
