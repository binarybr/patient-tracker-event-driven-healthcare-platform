package com.patienttracker.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/**
 * Supplies the key used by the gateway's Redis {@code RequestRateLimiter} filter
 * (wired to the auth routes in application.yml). Bucketing by client IP throttles
 * login/registration abuse from a single source.
 */
@Configuration
public class RateLimiterConfig {

    @Bean
    public KeyResolver ipKeyResolver() {
        return exchange -> {
            var addr = exchange.getRequest().getRemoteAddress();
            // Fall back to a constant when the remote address is unavailable so the
            // limiter still has a (shared) bucket rather than throwing.
            String ip = addr != null ? addr.getAddress().getHostAddress() : "unknown";
            return Mono.just(ip);
        };
    }
}
