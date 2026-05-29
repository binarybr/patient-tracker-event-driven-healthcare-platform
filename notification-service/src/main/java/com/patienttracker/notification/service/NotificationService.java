package com.patienttracker.notification.service;

import com.patienttracker.notification.kafka.AppointmentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Turns appointment events into emails for the patient and (where relevant) the doctor.
 * Recipient addresses are derived from the IDs in the event (e.g. {@code patient-<id>@...}),
 * so no lookup against other services is needed. Send failures are logged and swallowed —
 * a bad mail server must never break event processing or cause endless redelivery.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final JavaMailSender mailSender;

    public void notifyAppointmentCreated(AppointmentEvent event) {
        log.info("[NOTIFICATION] Appointment CREATED: id={}, patient={}, doctor={}, time={}",
                event.appointmentId(), event.patientId(), event.doctorId(), event.apptTime());
        sendEmail(
                "patient-" + event.patientId() + "@hospital.local",
                "Appointment Scheduled",
                String.format("Your appointment #%d has been scheduled for %s.",
                        event.appointmentId(), event.apptTime())
        );
        sendEmail(
                "doctor-" + event.doctorId() + "@hospital.local",
                "New Appointment Assigned",
                String.format("Appointment #%d assigned to you for %s (Patient ID: %d).",
                        event.appointmentId(), event.apptTime(), event.patientId())
        );
    }

    public void notifyAppointmentCancelled(AppointmentEvent event) {
        log.info("[NOTIFICATION] Appointment CANCELLED: id={}, patient={}, doctor={}",
                event.appointmentId(), event.patientId(), event.doctorId());
        sendEmail(
                "patient-" + event.patientId() + "@hospital.local",
                "Appointment Cancelled",
                String.format("Your appointment #%d scheduled for %s has been cancelled.",
                        event.appointmentId(), event.apptTime())
        );
        sendEmail(
                "doctor-" + event.doctorId() + "@hospital.local",
                "Appointment Cancelled",
                String.format("Appointment #%d for %s has been cancelled.",
                        event.appointmentId(), event.apptTime())
        );
    }

    public void notifyAppointmentReminder(AppointmentEvent event) {
        log.info("[NOTIFICATION] Appointment REMINDER: id={}, patient={}, doctor={}, time={}",
                event.appointmentId(), event.patientId(), event.doctorId(), event.apptTime());
        sendEmail(
                "patient-" + event.patientId() + "@hospital.local",
                "Appointment Reminder",
                String.format("Reminder: you have an upcoming appointment #%d on %s.",
                        event.appointmentId(), event.apptTime())
        );
        sendEmail(
                "doctor-" + event.doctorId() + "@hospital.local",
                "Appointment Reminder",
                String.format("Reminder: appointment #%d with patient ID %d is scheduled for %s.",
                        event.appointmentId(), event.patientId(), event.apptTime())
        );
    }

    public void notifyAppointmentCompleted(AppointmentEvent event) {
        log.info("[NOTIFICATION] Appointment COMPLETED: id={}, patient={}",
                event.appointmentId(), event.patientId());
        sendEmail(
                "patient-" + event.patientId() + "@hospital.local",
                "Appointment Completed",
                String.format("Your appointment #%d has been marked as completed. Thank you for visiting!",
                        event.appointmentId())
        );
    }

    private void sendEmail(String to, String subject, String body) {
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            mailSender.send(msg);
            log.debug("Email sent to {}: {}", to, subject);
        } catch (Exception e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage());
        }
    }
}
