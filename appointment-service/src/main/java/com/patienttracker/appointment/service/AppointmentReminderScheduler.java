package com.patienttracker.appointment.service;

import com.patienttracker.appointment.domain.Appointment;
import com.patienttracker.appointment.domain.AppointmentStatus;
import com.patienttracker.appointment.kafka.AppointmentEventProducer;
import com.patienttracker.appointment.repository.AppointmentRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Periodically emits reminder events for appointments coming up within the configured lead time
 * (default 24h, checked hourly — both tunable via {@code app.reminder.*}). Each appointment is
 * flagged {@code reminderSent=true} after publishing so it is reminded exactly once; the query
 * already excludes flagged and non-SCHEDULED rows.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppointmentReminderScheduler {

    private final AppointmentRepository repo;
    private final AppointmentEventProducer eventProducer;

    @Value("${app.reminder.lead-hours:24}")
    private long leadHours;

    @Scheduled(fixedDelayString = "${app.reminder.check-interval-ms:3600000}")
    @Transactional
    public void sendDueReminders() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime window = now.plusHours(leadHours);

        List<Appointment> due = repo.findByStatusAndReminderSentFalseAndApptTimeBetween(
                AppointmentStatus.SCHEDULED, now, window);

        if (due.isEmpty()) {
            return;
        }

        log.info("Sending {} appointment reminder(s) for appointments due before {}", due.size(), window);
        for (Appointment appt : due) {
            eventProducer.publishReminder(appt);
            appt.setReminderSent(true);   // mark so the next run won't remind it again
        }
        repo.saveAll(due);
    }
}
