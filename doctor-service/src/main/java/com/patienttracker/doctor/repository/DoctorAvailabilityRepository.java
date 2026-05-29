package com.patienttracker.doctor.repository;

import com.patienttracker.doctor.domain.DoctorAvailability;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Availability-slot persistence. The finder returns only {@code active} slots for a doctor,
 * so deactivated (retired) windows are excluded from what callers see.
 */
public interface DoctorAvailabilityRepository extends JpaRepository<DoctorAvailability, Long> {
    List<DoctorAvailability> findByDoctor_IdAndActiveTrue(Long doctorId);
}
