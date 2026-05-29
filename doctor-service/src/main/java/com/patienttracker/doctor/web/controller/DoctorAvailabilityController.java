package com.patienttracker.doctor.web.controller;

import com.patienttracker.doctor.domain.DoctorAvailability;
import com.patienttracker.doctor.service.DoctorAvailabilityService;
import com.patienttracker.doctor.web.dto.DoctorAvailabilityDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Doctor weekly-availability endpoints. Anyone authenticated may view a doctor's slots, but only
 * a DOCTOR may publish them (a doctor managing their own schedule); ADMIN or DOCTOR may retire a
 * slot. Note the create rule is role-based only — it does not verify the slot's doctorId matches
 * the caller's own profile.
 */
@RestController
@RequestMapping("/api/doctor-availability")
@RequiredArgsConstructor
public class DoctorAvailabilityController {

    private final DoctorAvailabilityService service;

    @GetMapping("/doctor/{doctorId}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public List<DoctorAvailability> findByDoctor(@PathVariable Long doctorId) {
        return service.findByDoctor(doctorId);
    }

    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<DoctorAvailability> create(@Valid @RequestBody DoctorAvailabilityDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dto));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        service.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
