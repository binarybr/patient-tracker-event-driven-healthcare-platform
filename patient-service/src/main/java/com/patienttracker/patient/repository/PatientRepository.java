package com.patienttracker.patient.repository;

import com.patienttracker.patient.domain.Patient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Patient persistence. The {@code DeletedFalse} finders implement soft-delete: normal reads
 * exclude rows flagged {@code deleted=true}, while the plain {@code JpaRepository} methods
 * (used by restore/hard-delete) can still reach them.
 */
public interface PatientRepository extends JpaRepository<Patient, Long> {
    List<Patient> findByDeletedFalse();
    Optional<Patient> findByIdAndDeletedFalse(Long id);
    Page<Patient> findByDeletedFalse(Pageable pageable);
}
