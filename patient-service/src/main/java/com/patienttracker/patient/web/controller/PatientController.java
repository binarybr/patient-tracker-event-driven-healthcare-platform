package com.patienttracker.patient.web.controller;

import com.patienttracker.patient.domain.Patient;
import com.patienttracker.patient.service.PatientService;
import com.patienttracker.patient.web.dto.PatientDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Patient CRUD endpoints. Role rules (via {@code @PreAuthorize}) reflect who should see what:
 * staff (ADMIN/DOCTOR) can list patients, a PATIENT can read a single record, and only ADMIN
 * may create or update. Destructive/lifecycle actions live in {@link AdminPatientController}.
 */
@RestController
@RequestMapping("/api/patients")
@RequiredArgsConstructor
public class PatientController {

    private final PatientService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public List<Patient> findAll() {
        return service.findAll();
    }

    @GetMapping("/paged")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public Page<Patient> findAllPaged(Pageable pageable) {
        return service.findAllPaged(pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public Patient findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Patient> create(@Valid @RequestBody PatientDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Patient update(@PathVariable Long id, @Valid @RequestBody PatientDto dto) {
        return service.update(id, dto);
    }

    @PatchMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public Patient updateSelf(@PathVariable Long id, @RequestBody PatientDto dto) {
        return service.update(id, dto);
    }
}
