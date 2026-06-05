package com.patienttracker.doctor.web.controller;

import com.patienttracker.doctor.domain.Doctor;
import com.patienttracker.doctor.service.DoctorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Admin-only doctor management, grouped behind one class-level {@code hasRole('ADMIN')} guard:
 * listing all (including deleted), the approval workflow (approve/reject), and the delete
 * lifecycle (soft-delete, restore, hard-delete). Routed under {@code /api/admin/doctors}.
 */
@RestController
@RequestMapping("/api/admin/doctors")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminDoctorController {

    private final DoctorService service;

    /** All doctors including soft-deleted ones — drives the admin manage/restore view. */
    @GetMapping
    public List<Doctor> findAll() {
        return service.findAllIncludingDeleted();
    }

    @PatchMapping("/{id}/approve")
    public ResponseEntity<Map<String, String>> approve(@PathVariable Long id) {
        service.approve(id);
        return ResponseEntity.ok(Map.of("message", "Doctor approved"));
    }

    @PatchMapping("/{id}/reject")
    public ResponseEntity<Map<String, String>> reject(@PathVariable Long id) {
        service.reject(id);
        return ResponseEntity.ok(Map.of("message", "Doctor rejected"));
    }

    @DeleteMapping("/{id}/soft")
    public ResponseEntity<Map<String, String>> softDelete(@PathVariable Long id) {
        service.softDelete(id);
        return ResponseEntity.ok(Map.of("message", "Doctor soft-deleted"));
    }

    @DeleteMapping("/{id}/hard")
    public ResponseEntity<Void> hardDelete(@PathVariable Long id) {
        service.hardDelete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/restore")
    public ResponseEntity<Map<String, String>> restore(@PathVariable Long id) {
        service.restore(id);
        return ResponseEntity.ok(Map.of("message", "Doctor restored"));
    }
}
