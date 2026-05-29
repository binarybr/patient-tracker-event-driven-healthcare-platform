package com.patienttracker.doctor.web.controller;

import com.patienttracker.doctor.domain.Doctor;
import com.patienttracker.doctor.service.DoctorService;
import com.patienttracker.doctor.web.dto.DoctorDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Doctor profile endpoints. Reads (list, approved-only, paged search, by id) are open to any
 * authenticated role since patients need to browse doctors; create/update are ADMIN-only.
 * Approval and deletion live in {@link AdminDoctorController}. The search endpoint caps page
 * size and accepts optional name/speciality/hospital filters.
 */
@RestController
@RequestMapping("/api/doctors")
@RequiredArgsConstructor
public class DoctorController {

    private final DoctorService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public List<Doctor> findAll() {
        return service.findAll();
    }

    @GetMapping("/approved")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public List<Doctor> findApproved() {
        return service.findApproved();
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public Page<Doctor> search(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String speciality,
            @RequestParam(required = false) String hospital,
            @RequestParam(defaultValue = "true") boolean approvedOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name") String sortBy) {
        // Clamp page size to 100 so a caller can't request an unbounded result set.
        var pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(sortBy).ascending());
        return service.search(name, speciality, hospital, approvedOnly, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','PATIENT')")
    public Doctor findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Doctor> create(@Valid @RequestBody DoctorDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Doctor update(@PathVariable Long id, @Valid @RequestBody DoctorDto dto) {
        return service.update(id, dto);
    }
}
