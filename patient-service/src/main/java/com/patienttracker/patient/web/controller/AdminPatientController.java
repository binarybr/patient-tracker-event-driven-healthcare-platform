package com.patienttracker.patient.web.controller;

import com.patienttracker.patient.domain.Patient;
import com.patienttracker.patient.service.PatientService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Admin-only patient lifecycle operations, separated from the main controller so the
 * destructive actions sit behind a single class-level {@code hasRole('ADMIN')} guard:
 * listing all (including deleted), soft-delete (reversible), restore, and hard-delete (permanent).
 */
@RestController
@RequestMapping("/api/admin/patients")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPatientController {

    private final PatientService service;

    /** All patients including soft-deleted ones — drives the admin manage/restore view. */
    @GetMapping
    public List<Patient> findAll() {
        return service.findAllIncludingDeleted();
    }

    @DeleteMapping("/{id}/soft")
    public ResponseEntity<Map<String, String>> softDelete(@PathVariable Long id) {
        service.softDelete(id);
        return ResponseEntity.ok(Map.of("message", "Patient soft-deleted"));
    }

    @DeleteMapping("/{id}/hard")
    public ResponseEntity<Void> hardDelete(@PathVariable Long id) {
        service.hardDelete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/restore")
    public ResponseEntity<Map<String, String>> restore(@PathVariable Long id) {
        service.restore(id);
        return ResponseEntity.ok(Map.of("message", "Patient restored"));
    }
}
