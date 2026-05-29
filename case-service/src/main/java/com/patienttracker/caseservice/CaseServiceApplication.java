package com.patienttracker.caseservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Owns the medical-case aggregate ({@code case_db}): cases plus an append-only version history.
 * Unlike the patient/doctor/appointment services it uses no Redis cache — case reads aren't
 * hot and every edit must be reflected immediately in the audit trail.
 */
@SpringBootApplication
@EnableDiscoveryClient
public class CaseServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CaseServiceApplication.class, args);
    }
}
