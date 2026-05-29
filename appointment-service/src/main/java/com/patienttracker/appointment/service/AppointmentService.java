package com.patienttracker.appointment.service;

import com.patienttracker.appointment.domain.Appointment;
import com.patienttracker.appointment.domain.AppointmentStatus;
import com.patienttracker.appointment.kafka.AppointmentEventProducer;
import com.patienttracker.appointment.repository.AppointmentRepository;
import com.patienttracker.appointment.web.dto.AppointmentDto;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Appointment lifecycle logic. Each state change (create/cancel/complete) is
 * {@code @Transactional} and publishes the matching Kafka event after the row is saved, so a
 * notification only goes out for a change that actually persisted. Illegal transitions are
 * rejected (can't cancel a completed appointment, can't complete a cancelled one). Single reads
 * are cached under {@code appointments}; create evicts all entries, status changes evict the key.
 */
@Service
@RequiredArgsConstructor
public class AppointmentService {

    private final AppointmentRepository repo;
    private final AppointmentEventProducer eventProducer;

    public List<Appointment> findAll() {
        return repo.findAll();
    }

    public List<Appointment> findByPatient(Long patientId) {
        return repo.findByPatientId(patientId);
    }

    public List<Appointment> findByDoctor(Long doctorId) {
        return repo.findByDoctorId(doctorId);
    }

    @Cacheable(value = "appointments", key = "#id")
    public Appointment findById(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found"));
    }

    @Transactional
    @CacheEvict(value = "appointments", allEntries = true)
    public Appointment create(AppointmentDto dto) {
        AppointmentStatus status = dto.status() != null && !dto.status().isBlank()
                ? AppointmentStatus.valueOf(dto.status().toUpperCase())
                : AppointmentStatus.SCHEDULED;

        Appointment appt = Appointment.builder()
                .caseId(dto.caseId())
                .patientId(dto.patientId())
                .doctorId(dto.doctorId())
                .apptTime(dto.apptTime())
                .status(status)
                .build();

        appt = repo.save(appt);
        // Publish Kafka event asynchronously
        eventProducer.publishCreated(appt);
        return appt;
    }

    @Transactional
    @CacheEvict(value = "appointments", key = "#id")
    public Appointment cancel(Long id) {
        Appointment appt = findById(id);
        if (appt.getStatus() == AppointmentStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot cancel a completed appointment");
        }
        appt.setStatus(AppointmentStatus.CANCELLED);
        appt = repo.save(appt);
        eventProducer.publishCancelled(appt);
        return appt;
    }

    @Transactional
    @CacheEvict(value = "appointments", key = "#id")
    public Appointment complete(Long id) {
        Appointment appt = findById(id);
        if (appt.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot complete a cancelled appointment");
        }
        appt.setStatus(AppointmentStatus.COMPLETED);
        appt = repo.save(appt);
        eventProducer.publishCompleted(appt);
        return appt;
    }
}
