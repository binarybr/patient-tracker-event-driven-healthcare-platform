package com.patienttracker.auth.repository;

import com.patienttracker.auth.domain.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Refresh-token persistence. Lookup is by hash (the raw token is never stored) so the refresh
 * flow can find, validate, and rotate the presented token.
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);
}
