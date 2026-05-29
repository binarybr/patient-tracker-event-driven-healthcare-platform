package com.patienttracker.auth.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * A stored refresh token (table {@code refresh_tokens}). Only the SHA-256 {@code tokenHash} is
 * persisted, never the raw token. Refresh uses rotation: presenting a token marks it
 * {@code revoked} and links it to its successor via {@code replacedBy}, so a leaked old token
 * can't be reused and reuse can be detected.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String subject; // user email

    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Builder.Default
    @Column(nullable = false)
    private boolean revoked = false;

    @Column(name = "replaced_by")
    private String replacedBy;
}
