package com.patienttracker.notification.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Minimal HTTP surface for this otherwise event-only service. The gateway routes
 * {@code /api/notifications/**} here, giving callers a way to confirm the service is
 * reachable through discovery even though it exposes no business endpoints.
 */
@RestController
@RequestMapping("/api/notifications")
public class HealthController {

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "notification-service");
    }
}
