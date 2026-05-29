package com.patienttracker.caseservice.service;

import com.patienttracker.caseservice.domain.MedicalCase;
import com.patienttracker.caseservice.repository.MedicalCaseRepository;
import com.patienttracker.caseservice.web.dto.CaseDto;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Medical-case business logic. Create and update are {@code @Transactional} because each also
 * writes a version snapshot via {@link MedicalCaseVersionService} — the case row and its
 * history entry must commit together. Status changes (OPEN/CLOSED) are not snapshotted since
 * they don't alter the clinical content.
 */
@Service
@RequiredArgsConstructor
public class MedicalCaseService {

    private final MedicalCaseRepository repo;
    private final MedicalCaseVersionService versionService;

    public List<MedicalCase> findAll() {
        return repo.findAll();
    }

    public List<MedicalCase> findByPatient(Long patientId) {
        return repo.findByPatientId(patientId);
    }

    public List<MedicalCase> findByDoctor(Long doctorId) {
        return repo.findByDoctorId(doctorId);
    }

    public MedicalCase findById(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Case not found"));
    }

    @Transactional
    public MedicalCase create(CaseDto dto) {
        MedicalCase mc = MedicalCase.builder()
                .patientId(dto.patientId())
                .doctorId(dto.doctorId())
                .title(dto.title())
                .diagnosis(dto.diagnosis())
                .symptoms(dto.symptoms())
                .medicines(dto.medicines())
                .status("OPEN")
                .build();
        mc = repo.save(mc);
        versionService.snapshot(mc);
        return mc;
    }

    @Transactional
    public MedicalCase update(Long id, CaseDto dto) {
        MedicalCase mc = findById(id);
        if (dto.title()     != null) mc.setTitle(dto.title());
        if (dto.diagnosis() != null) mc.setDiagnosis(dto.diagnosis());
        if (dto.symptoms()  != null) mc.setSymptoms(dto.symptoms());
        if (dto.medicines() != null) mc.setMedicines(dto.medicines());
        mc = repo.save(mc);
        versionService.snapshot(mc);
        return mc;
    }

    public MedicalCase changeStatus(Long id, String status) {
        MedicalCase mc = findById(id);
        mc.setStatus(status.toUpperCase());
        return repo.save(mc);
    }
}
