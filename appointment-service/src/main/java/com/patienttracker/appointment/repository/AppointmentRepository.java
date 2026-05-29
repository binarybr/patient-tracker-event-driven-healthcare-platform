package com.patienttracker.appointment.repository;

import com.patienttracker.appointment.domain.Appointment;
import com.patienttracker.appointment.domain.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Appointment persistence. {@code patientId}/{@code doctorId} are cross-service ID references.
 * The last finder powers the reminder scheduler: it selects upcoming SCHEDULED appointments
 * within the lead-time window that haven't been reminded yet ({@code reminderSent=false}).
 */
public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByPatientId(Long patientId);
    List<Appointment> findByDoctorId(Long doctorId);
    List<Appointment> findByDoctorIdAndApptTimeBetween(Long doctorId, LocalDateTime from, LocalDateTime to);

    List<Appointment> findByStatusAndReminderSentFalseAndApptTimeBetween(
            AppointmentStatus status, LocalDateTime from, LocalDateTime to);
}
