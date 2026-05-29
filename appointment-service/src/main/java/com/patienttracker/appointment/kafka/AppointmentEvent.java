package com.patienttracker.appointment.kafka;

import java.time.LocalDateTime;

/**
 * The event payload published to the appointment topics. It is self-contained (all IDs, the
 * appointment time, status, and when it occurred) so consumers like notification-service never
 * need to call back into this service. notification-service keeps its own matching copy.
 */
public record AppointmentEvent(
        String eventType,        // CREATED | CANCELLED | COMPLETED | REMINDER
        Long appointmentId,
        Long caseId,
        Long patientId,
        Long doctorId,
        LocalDateTime apptTime,
        String status,
        LocalDateTime occurredAt
) {}
