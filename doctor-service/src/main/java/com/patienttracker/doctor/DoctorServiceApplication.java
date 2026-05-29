package com.patienttracker.doctor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Owns the doctor aggregate ({@code doctor_db}): doctor profiles, the approval workflow, and
 * weekly availability slots. {@code @EnableCaching} backs the Redis caches used for
 * single-doctor and per-doctor-availability lookups.
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableCaching
public class DoctorServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(DoctorServiceApplication.class, args);
    }
}
