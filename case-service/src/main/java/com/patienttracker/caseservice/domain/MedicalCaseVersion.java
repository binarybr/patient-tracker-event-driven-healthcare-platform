package com.patienttracker.caseservice.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * An immutable snapshot of a {@link MedicalCase}'s clinical fields, written every time the case
 * is created or updated. The {@code version} number increments per case, giving an append-only
 * audit trail of how a diagnosis/treatment evolved. Rows are never updated after insert, so it
 * only stamps {@code updatedAt} on persist.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "medical_case_versions")
public class MedicalCaseVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "case_id")
    private MedicalCase medicalCase;

    @Column(nullable = false)
    private Integer version;

    @Column(columnDefinition = "TEXT")
    private String diagnosis;

    @Column(columnDefinition = "TEXT")
    private String symptoms;

    @Column(columnDefinition = "TEXT")
    private String medicines;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() { updatedAt = LocalDateTime.now(); }
}
