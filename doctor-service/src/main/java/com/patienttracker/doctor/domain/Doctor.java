package com.patienttracker.doctor.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * A doctor profile (table {@code doctors}). Two flags drive the workflow: {@code approved}
 * gates whether the doctor is visible in approved-only/patient-facing views (new doctors start
 * unapproved), and {@code deleted} provides soft-delete. Timestamps are set by the lifecycle
 * callbacks; the schema is owned by Flyway.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "doctors")
public class Doctor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String speciality;
    private String hospital;
    private String address;
    private String phone;
    private String gender;

    @Builder.Default
    @Column(nullable = false)
    private boolean approved = false;

    @Builder.Default
    @Column(nullable = false)
    private boolean deleted = false;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // Stamp create/update times automatically so callers never set them by hand.
    @PrePersist
    void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }
}
