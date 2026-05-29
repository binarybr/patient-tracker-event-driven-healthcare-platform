package com.patienttracker.appointment.kafka;

import com.patienttracker.appointment.domain.Appointment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Publishes appointment lifecycle events to Kafka. Each lifecycle method maps to a dedicated
 * topic; messages are keyed by appointment id so all events for one appointment land on the same
 * partition and stay ordered. Send results are logged but not awaited — publishing is
 * fire-and-forget so it never blocks the caller's transaction.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentEventProducer {

    static final String TOPIC_APPOINTMENT_CREATED   = "appointment.created";
    static final String TOPIC_APPOINTMENT_CANCELLED = "appointment.cancelled";
    static final String TOPIC_APPOINTMENT_COMPLETED = "appointment.completed";
    static final String TOPIC_APPOINTMENT_REMINDER  = "appointment.reminder";

    private final KafkaTemplate<String, AppointmentEvent> kafkaTemplate;

    public void publishCreated(Appointment appt) {
        publish(TOPIC_APPOINTMENT_CREATED, "CREATED", appt);
    }

    public void publishReminder(Appointment appt) {
        publish(TOPIC_APPOINTMENT_REMINDER, "REMINDER", appt);
    }

    public void publishCancelled(Appointment appt) {
        publish(TOPIC_APPOINTMENT_CANCELLED, "CANCELLED", appt);
    }

    public void publishCompleted(Appointment appt) {
        publish(TOPIC_APPOINTMENT_COMPLETED, "COMPLETED", appt);
    }

    private void publish(String topic, String eventType, Appointment appt) {
        AppointmentEvent event = new AppointmentEvent(
                eventType,
                appt.getId(),
                appt.getCaseId(),
                appt.getPatientId(),
                appt.getDoctorId(),
                appt.getApptTime(),
                appt.getStatus().name(),
                LocalDateTime.now()
        );
        kafkaTemplate.send(topic, String.valueOf(appt.getId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish {} event for appointment {}", eventType, appt.getId(), ex);
                    } else {
                        log.info("Published {} event for appointment {} to topic {}",
                                eventType, appt.getId(), topic);
                    }
                });
    }
}
