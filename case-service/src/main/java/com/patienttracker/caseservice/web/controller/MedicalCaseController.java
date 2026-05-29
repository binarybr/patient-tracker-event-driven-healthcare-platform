package com.patienttracker.caseservice.web.controller;

import com.patienttracker.caseservice.domain.MedicalCase;
import com.patienttracker.caseservice.domain.MedicalCaseVersion;
import com.patienttracker.caseservice.service.MedicalCaseService;
import com.patienttracker.caseservice.service.MedicalCaseVersionService;
import com.patienttracker.caseservice.web.dto.CaseDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Medical-case endpoints. Clinical staff (ADMIN/DOCTOR) manage cases; a PATIENT may read a
 * single case, their own cases, and case history but cannot list all or edit. Creating/updating
 * a case also records a version snapshot (handled in the service layer).
 */
@RestController
@RequestMapping("/api/cases")
@RequiredArgsConstructor
public class MedicalCaseController {

    private final MedicalCaseService service;
    private final MedicalCaseVersionService versionService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public List<MedicalCase> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public MedicalCase findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @GetMapping("/patient/{patientId}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public List<MedicalCase> findByPatient(@PathVariable Long patientId) {
        return service.findByPatient(patientId);
    }

    @GetMapping("/doctor/{doctorId}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public List<MedicalCase> findByDoctor(@PathVariable Long doctorId) {
        return service.findByDoctor(doctorId);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public ResponseEntity<MedicalCase> create(@Valid @RequestBody CaseDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public MedicalCase update(@PathVariable Long id, @RequestBody CaseDto dto) {
        return service.update(id, dto);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public MedicalCase changeStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return service.changeStatus(id, body.get("status"));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public List<MedicalCaseVersion> getHistory(@PathVariable Long id) {
        return versionService.getHistory(id);
    }
}
