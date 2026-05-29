package com.patienttracker.notification.kafka;

import com.patienttracker.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Subscribes to the four appointment topics and dispatches each event to the matching
 * {@link NotificationService} method. All listeners share the {@code notification-service}
 * consumer group so the work is balanced across instances and each event is handled once
 * per group.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentEventConsumer {

    private final NotificationService notificationService;

    @KafkaListener(
            topics = "appointment.created",
            groupId = "notification-service",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onAppointmentCreated(
            @Payload AppointmentEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        log.info("Received appointment.created event: id={}, partition={}, offset={}",
                event.appointmentId(), partition, offset);
        notificationService.notifyAppointmentCreated(event);
    }

    @KafkaListener(
            topics = "appointment.cancelled",
            groupId = "notification-service",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onAppointmentCancelled(@Payload AppointmentEvent event) {
        log.info("Received appointment.cancelled event: id={}", event.appointmentId());
        notificationService.notifyAppointmentCancelled(event);
    }

    @KafkaListener(
            topics = "appointment.completed",
            groupId = "notification-service",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onAppointmentCompleted(@Payload AppointmentEvent event) {
        log.info("Received appointment.completed event: id={}", event.appointmentId());
        notificationService.notifyAppointmentCompleted(event);
    }

    @KafkaListener(
            topics = "appointment.reminder",
            groupId = "notification-service",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onAppointmentReminder(@Payload AppointmentEvent event) {
        log.info("Received appointment.reminder event: id={}", event.appointmentId());
        notificationService.notifyAppointmentReminder(event);
    }
}
