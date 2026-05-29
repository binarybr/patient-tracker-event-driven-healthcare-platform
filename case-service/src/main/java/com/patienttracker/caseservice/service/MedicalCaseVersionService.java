package com.patienttracker.caseservice.service;

import com.patienttracker.caseservice.domain.MedicalCase;
import com.patienttracker.caseservice.domain.MedicalCaseVersion;
import com.patienttracker.caseservice.repository.MedicalCaseVersionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Maintains the append-only version history for cases. {@link #snapshot} captures the current
 * clinical fields as the next sequential version (starting at 1); it is called by
 * {@code MedicalCaseService} inside the same transaction as each create/update.
 */
@Service
@RequiredArgsConstructor
public class MedicalCaseVersionService {

    private final MedicalCaseVersionRepository versionRepo;

    public void snapshot(MedicalCase mc) {
        // Next version = current max + 1, or 1 for a brand-new case with no history yet.
        int nextVersion = versionRepo.findMaxVersionByCaseId(mc.getId()).map(v -> v + 1).orElse(1);
        versionRepo.save(MedicalCaseVersion.builder()
                .medicalCase(mc)
                .version(nextVersion)
                .diagnosis(mc.getDiagnosis())
                .symptoms(mc.getSymptoms())
                .medicines(mc.getMedicines())
                .build());
    }

    public List<MedicalCaseVersion> getHistory(Long caseId) {
        return versionRepo.findByMedicalCase_IdOrderByVersionDesc(caseId);
    }
}
