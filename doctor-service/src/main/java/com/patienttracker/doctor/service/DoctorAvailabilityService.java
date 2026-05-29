package com.patienttracker.doctor.service;

import com.patienttracker.doctor.domain.DoctorAvailability;
import com.patienttracker.doctor.repository.DoctorAvailabilityRepository;
import com.patienttracker.doctor.repository.DoctorRepository;
import com.patienttracker.doctor.web.dto.DoctorAvailabilityDto;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Manages doctors' weekly availability slots, cached per doctor under {@code doctor-availability}.
 * Creating a slot verifies the doctor exists first; deactivation is a soft retire (sets
 * {@code active=false}) and evicts the whole cache since the cached list is keyed per doctor.
 */
@Service
@RequiredArgsConstructor
public class DoctorAvailabilityService {

    private final DoctorAvailabilityRepository availRepo;
    private final DoctorRepository doctorRepo;

    @Cacheable(value = "doctor-availability", key = "#doctorId")
    public List<DoctorAvailability> findByDoctor(Long doctorId) {
        return availRepo.findByDoctor_IdAndActiveTrue(doctorId);
    }

    @CacheEvict(value = "doctor-availability", key = "#dto.doctorId()")
    public DoctorAvailability create(DoctorAvailabilityDto dto) {
        var doctor = doctorRepo.findById(dto.doctorId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Doctor not found"));
        return availRepo.save(DoctorAvailability.builder()
                .doctor(doctor)
                .dayOfWeek(dto.dayOfWeek())
                .startTime(dto.startTime())
                .endTime(dto.endTime())
                .active(true)
                .build());
    }

    @CacheEvict(value = "doctor-availability", allEntries = true)
    public void deactivate(Long id) {
        DoctorAvailability slot = availRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Availability slot not found"));
        slot.setActive(false);
        availRepo.save(slot);
    }
}
