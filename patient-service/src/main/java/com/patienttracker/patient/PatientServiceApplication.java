package com.patienttracker.patient;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Owns the patient profile aggregate (its own {@code patient_db} schema). {@code @EnableCaching}
 * turns on the Redis-backed cache used by {@code PatientService} for single-patient lookups.
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableCaching
public class PatientServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(PatientServiceApplication.class, args);
    }
}
