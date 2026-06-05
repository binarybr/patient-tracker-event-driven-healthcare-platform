package com.patienttracker.doctor.service;

import com.patienttracker.doctor.domain.Doctor;
import com.patienttracker.doctor.repository.DoctorRepository;
import com.patienttracker.doctor.web.dto.DoctorDto;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Doctor business logic: listing, search, the approve/reject workflow, and the soft-delete
 * lifecycle. Single-doctor reads are cached under {@code doctors}; writes evict that key, and
 * create evicts all entries since it changes list/search results. New doctors start
 * unapproved and must be approved before they appear in approved-only views.
 */
@Service
@RequiredArgsConstructor
public class DoctorService {

    private final DoctorRepository repo;

    // Admin view: every doctor including soft-deleted ones, so they can be restored or purged.
    public List<Doctor> findAllIncludingDeleted() {
        return repo.findAll();
    }

    public List<Doctor> findAll() {
        return repo.findByDeletedFalse();
    }

    public List<Doctor> findApproved() {
        return repo.findByApprovedTrueAndDeletedFalse();
    }

    public Page<Doctor> search(String name, String speciality, String hospital,
                               boolean approvedOnly, Pageable pageable) {
        // Normalize blank filters to null so the repository's "IS NULL OR ..." clauses skip them.
        return repo.search(
                StringUtils.hasText(name) ? name : null,
                StringUtils.hasText(speciality) ? speciality : null,
                StringUtils.hasText(hospital) ? hospital : null,
                approvedOnly,
                pageable);
    }

    @Cacheable(value = "doctors", key = "#id")
    public Doctor findById(Long id) {
        return repo.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doctor not found"));
    }

    @CacheEvict(value = "doctors", allEntries = true)
    public Doctor create(DoctorDto dto) {
        Doctor d = Doctor.builder()
                .name(dto.name())
                .speciality(dto.speciality())
                .hospital(dto.hospital())
                .address(dto.address())
                .phone(dto.phone())
                .gender(dto.gender())
                .approved(dto.approved() != null && dto.approved())
                .build();
        return repo.save(d);
    }

    @CacheEvict(value = "doctors", key = "#id")
    public Doctor update(Long id, DoctorDto dto) {
        Doctor d = findById(id);
        if (dto.name()      != null) d.setName(dto.name());
        if (dto.speciality()!= null) d.setSpeciality(dto.speciality());
        if (dto.hospital()  != null) d.setHospital(dto.hospital());
        if (dto.address()   != null) d.setAddress(dto.address());
        if (dto.phone()     != null) d.setPhone(dto.phone());
        if (dto.gender()    != null) d.setGender(dto.gender());
        if (dto.approved()  != null) d.setApproved(dto.approved());
        return repo.save(d);
    }

    @CacheEvict(value = "doctors", key = "#id")
    public void approve(Long id) {
        Doctor d = findById(id);
        d.setApproved(true);
        repo.save(d);
    }

    @CacheEvict(value = "doctors", key = "#id")
    public void reject(Long id) {
        Doctor d = findById(id);
        d.setApproved(false);
        repo.save(d);
    }

    @CacheEvict(value = "doctors", key = "#id")
    public void softDelete(Long id) {
        Doctor d = findById(id);
        d.setDeleted(true);
        repo.save(d);
    }

    @CacheEvict(value = "doctors", key = "#id")
    public void restore(Long id) {
        Doctor d = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doctor not found"));
        d.setDeleted(false);
        repo.save(d);
    }

    public void hardDelete(Long id) {
        repo.deleteById(id);
    }
}
