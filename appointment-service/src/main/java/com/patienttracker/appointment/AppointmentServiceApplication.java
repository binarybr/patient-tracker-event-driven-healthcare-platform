package com.patienttracker.appointment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Owns the appointment aggregate ({@code appointment_db}) and is the system's event source:
 * every booking/cancel/complete publishes a Kafka event. {@code @EnableCaching} backs the
 * single-appointment cache, and {@code @EnableScheduling} drives the reminder job
 * ({@link com.patienttracker.appointment.service.AppointmentReminderScheduler}).
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableCaching
@EnableScheduling
public class AppointmentServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AppointmentServiceApplication.class, args);
    }
}
