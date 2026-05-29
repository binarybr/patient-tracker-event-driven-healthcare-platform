package com.patienttracker.auth.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * A login account (table {@code users}) — the only identity record in the system. Holds the
 * BCrypt {@code passwordHash}, a single {@code role} (ADMIN/DOCTOR/PATIENT), and
 * activation/lock state. {@code doctorId}/{@code patientId} optionally link the login to a
 * profile owned by another service (set via link-profile). {@link #isEnabled()} gates login.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String role; // ADMIN | DOCTOR | PATIENT

    @Builder.Default
    @Column(nullable = false)
    private String status = "ACTIVE"; // ACTIVE | LOCKED

    // IDs reference profiles managed by patient-service / doctor-service
    @Column(name = "doctor_id")
    private Long doctorId;

    @Column(name = "patient_id")
    private Long patientId;

    @Builder.Default
    @Column(nullable = false)
    private boolean locked = false;

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(name = "password_changed_at")
    private LocalDateTime passwordChangedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }

    public boolean isEnabled() {
        return !locked && "ACTIVE".equalsIgnoreCase(status);
    }
}
