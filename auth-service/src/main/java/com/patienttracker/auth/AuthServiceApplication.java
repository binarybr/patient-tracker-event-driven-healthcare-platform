package com.patienttracker.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Identity provider for the whole system ({@code auth_db}): registration, login, JWT
 * issue/refresh/logout, user management, and password reset. It is the one service that mints
 * and signs tokens; the gateway only verifies them. {@code @EnableAsync} lets side tasks such
 * as password-reset email dispatch run off the request thread.
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableAsync
public class AuthServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
