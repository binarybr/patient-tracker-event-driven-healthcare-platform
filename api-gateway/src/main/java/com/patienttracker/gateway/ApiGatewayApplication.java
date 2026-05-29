package com.patienttracker.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * Spring Cloud Gateway — the single public entry point for the whole system. It routes
 * requests to the right service (via Eureka load balancing), validates JWTs, rate-limits
 * auth traffic, and applies CORS. Routing and CORS are declared in application.yml;
 * authentication is enforced by {@code JwtAuthenticationFilter}.
 */
@SpringBootApplication
@EnableDiscoveryClient
public class ApiGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
