package com.patienttracker.auth.repository;

import com.patienttracker.auth.domain.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * User account persistence. Email is the natural login key: {@link #findByEmail} backs
 * authentication and the {@code /me} lookups, while {@link #existsByEmail} guards registration
 * against duplicates.
 */
public interface UserRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByEmail(String email);
    boolean existsByEmail(String email);
}
