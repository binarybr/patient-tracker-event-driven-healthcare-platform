package com.patienttracker.gateway.filter;

import com.patienttracker.gateway.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;

/**
 * Edge authentication for every routed request. This is where the JWT is verified exactly
 * once for the whole system: it checks the signature, rejects tokens that were blacklisted
 * on logout (Redis), and — on success — strips the identity out of the token and forwards it
 * to downstream services as trusted {@code X-User-Email} / {@code X-User-Role} headers.
 * Downstream services therefore never parse the JWT themselves; they trust these headers
 * (see each service's {@code HeaderAuthFilter}). Runs as a {@link GlobalFilter} ahead of
 * routing (see {@link #getOrder()}).
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private final JwtService jwtService;
    private final ReactiveStringRedisTemplate redisTemplate;

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh",
            "/api/auth/forget-password",
            "/api/auth/reset-password",
            "/api/health",
            "/actuator",
            "/swagger-ui",
            "/v3/api-docs",
            "/webjars",
            "/aggregate"
    );

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        if (PUBLIC_PATHS.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        String token = authHeader.substring(7);

        if (!jwtService.isValid(token)) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        String tokenHash = sha256Hex(token);

        // Check Redis blacklist (populated on logout)
        return redisTemplate.hasKey("jwt:blacklist:" + tokenHash)
                .flatMap(blacklisted -> {
                    if (Boolean.TRUE.equals(blacklisted)) {
                        return reject(exchange, HttpStatus.UNAUTHORIZED);
                    }

                    String email = jwtService.extractSubject(token);
                    String role  = jwtService.extractRole(token);

                    // Forward user context as trusted headers to downstream services
                    ServerHttpRequest mutated = exchange.getRequest().mutate()
                            .header("X-User-Email", email != null ? email : "")
                            .header("X-User-Role",  role  != null ? role  : "")
                            .build();

                    return chain.filter(exchange.mutate().request(mutated).build());
                });
    }

    @Override
    public int getOrder() {
        // Negative order => runs before the routing/forwarding filters, so unauthenticated
        // requests are rejected before they ever reach a downstream service.
        return -100;
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }

    // Must match the hashing auth-service uses for the blacklist key, otherwise a logged-out
    // token would never be found here. Tokens are hashed (not stored raw) to keep Redis keys
    // bounded and to avoid persisting full credentials.
    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            return input;
        }
    }
}
