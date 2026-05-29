package com.patienttracker.caseservice.repository;

import com.patienttracker.caseservice.domain.MedicalCaseVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Version-history persistence. The ordered finder returns newest-first for display;
 * {@link #findMaxVersionByCaseId} gives the current highest version so the service can compute
 * the next version number when snapshotting a change.
 */
public interface MedicalCaseVersionRepository extends JpaRepository<MedicalCaseVersion, Long> {
    List<MedicalCaseVersion> findByMedicalCase_IdOrderByVersionDesc(Long caseId);

    @Query("SELECT MAX(v.version) FROM MedicalCaseVersion v WHERE v.medicalCase.id = :caseId")
    Optional<Integer> findMaxVersionByCaseId(Long caseId);
}
