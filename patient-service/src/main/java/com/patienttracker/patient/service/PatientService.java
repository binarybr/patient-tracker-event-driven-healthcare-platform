package com.patienttracker.patient.service;

import com.patienttracker.patient.domain.Patient;
import com.patienttracker.patient.repository.PatientRepository;
import com.patienttracker.patient.web.dto.PatientDto;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Patient business logic over {@link PatientRepository}. Reads ignore soft-deleted rows;
 * single-patient lookups are cached in Redis under the {@code patients} cache. Any write
 * evicts the cache (mutations evict the one key; create evicts all entries because list/paged
 * views would otherwise go stale) to avoid serving outdated data.
 */
@Service
@RequiredArgsConstructor
public class PatientService {

    private final PatientRepository repo;

    public List<Patient> findAll() {
        return repo.findByDeletedFalse();
    }

    // Admin view: every patient including soft-deleted ones, so they can be restored or purged.
    public List<Patient> findAllIncludingDeleted() {
        return repo.findAll();
    }

    public Page<Patient> findAllPaged(Pageable pageable) {
        return repo.findByDeletedFalse(pageable);
    }

    @Cacheable(value = "patients", key = "#id")
    public Patient findById(Long id) {
        return repo.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient not found"));
    }

    @CacheEvict(value = "patients", allEntries = true)
    public Patient create(PatientDto dto) {
        Patient p = Patient.builder()
                .name(dto.name())
                .dateOfBirth(dto.dateOfBirth())
                .address(dto.address())
                .phone(dto.phone())
                .gender(dto.gender())
                .build();
        return repo.save(p);
    }

    @CacheEvict(value = "patients", key = "#id")
    public Patient update(Long id, PatientDto dto) {
        Patient p = findById(id);
        if (dto.name()        != null) p.setName(dto.name());
        if (dto.dateOfBirth() != null) p.setDateOfBirth(dto.dateOfBirth());
        if (dto.address()     != null) p.setAddress(dto.address());
        if (dto.phone()       != null) p.setPhone(dto.phone());
        if (dto.gender()      != null) p.setGender(dto.gender());
        return repo.save(p);
    }

    // Soft delete: keep the row but flag it so it disappears from normal reads and can be restored.
    @CacheEvict(value = "patients", key = "#id")
    public void softDelete(Long id) {
        Patient p = findById(id);
        p.setDeleted(true);
        repo.save(p);
    }

    // Restore must use the plain finder (not findById) so it can locate the soft-deleted row.
    @CacheEvict(value = "patients", key = "#id")
    public void restore(Long id) {
        Patient p = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient not found"));
        p.setDeleted(false);
        repo.save(p);
    }

    // Hard delete physically removes the row — irreversible, admin-only.
    public void hardDelete(Long id) {
        repo.deleteById(id);
    }
}
