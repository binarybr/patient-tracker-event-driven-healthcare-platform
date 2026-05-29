package com.patienttracker.patient.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A patient profile (table {@code patients}). The {@code deleted} flag drives soft-delete:
 * flagged rows are hidden from normal reads but retained for restore/audit. Timestamps are
 * maintained automatically by the JPA lifecycle callbacks below. The schema is owned by
 * Flyway; this entity must stay in sync with it ({@code ddl-auto: validate}).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "patients")
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    private String address;
    private String phone;
    private String gender;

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
