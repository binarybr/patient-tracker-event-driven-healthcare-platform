package com.patienttracker.registry;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * Eureka discovery server. Every other service registers here on startup and looks up
 * peers through it, so the gateway can route to {@code lb://<service>} without hard-coded
 * hosts. This is the only module that runs as a Eureka *server*; all others are clients.
 */
@SpringBootApplication
@EnableEurekaServer
public class ServiceRegistryApplication {
    public static void main(String[] args) {
        SpringApplication.run(ServiceRegistryApplication.class, args);
    }
}
