package com.patienttracker.caseservice.repository;

import com.patienttracker.caseservice.domain.MedicalCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Case persistence. Lookups by {@code patientId}/{@code doctorId} query the plain ID columns
 * (these reference profiles owned by other services — there is no JPA join across boundaries).
 */
public interface MedicalCaseRepository extends JpaRepository<MedicalCase, Long> {
    List<MedicalCase> findByPatientId(Long patientId);
    List<MedicalCase> findByDoctorId(Long doctorId);
}
