package com.patienttracker.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Stateless, event-driven service. It owns no database: it only consumes appointment
 * lifecycle events from Kafka and turns them into emails. Because it reacts to events
 * rather than serving requests, it can scale independently of the rest of the system.
 */
@SpringBootApplication
@EnableDiscoveryClient
public class NotificationServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}
