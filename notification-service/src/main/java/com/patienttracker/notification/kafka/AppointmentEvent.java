package com.patienttracker.notification.kafka;

import java.time.LocalDateTime;

/**
 * Consumer-side copy of the appointment event payload published by appointment-service.
 * It is intentionally self-contained (carries all the IDs and timing the notifier needs)
 * so this service never has to call back into other services to build a message.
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
