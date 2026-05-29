package com.patienttracker.auth.repository;

import com.patienttracker.auth.domain.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Password-reset-token persistence. Lookup is by hash so a submitted reset token can be matched,
 * then checked for expiry/used state before allowing a password change.
 */
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);
}
