package com.patienttracker.auth.service;

import com.patienttracker.auth.domain.RefreshToken;
import com.patienttracker.auth.domain.UserAccount;
import com.patienttracker.auth.repository.RefreshTokenRepository;
import com.patienttracker.auth.repository.UserRepository;
import com.patienttracker.auth.security.JwtService;
import com.patienttracker.auth.security.TokenHash;
import com.patienttracker.auth.web.dto.AuthResponseDto;
import com.patienttracker.auth.web.dto.LoginRequestDto;
import com.patienttracker.auth.web.dto.RegisterRequestDto;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * Core authentication flows: register, login, refresh, and logout. Login/register issue an
 * access+refresh pair (the refresh token is stored hashed). Refresh uses rotation — the
 * presented token is revoked and replaced — so a stolen refresh token can't be reused. Logout
 * adds the access token's hash to a Redis blacklist for its remaining lifetime, which the
 * gateway and {@code JwtAuthFilter} both honour.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authManager;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenRepository refreshRepo;
    private final TokenHash tokenHash;
    private final StringRedisTemplate redisTemplate;

    private AuthResponseDto issueTokens(UserAccount user) {
        String access  = jwtService.generateAccessToken(user.getEmail(), user.getRole());
        String refresh = jwtService.generateRefreshToken(user.getEmail());
        refreshRepo.save(RefreshToken.builder()
                .subject(user.getEmail())
                .tokenHash(tokenHash.hash(refresh))
                .expiresAt(LocalDateTime.now().plusDays(14))
                .build());
        return new AuthResponseDto(access, refresh, "Bearer");
    }

    public AuthResponseDto register(RegisterRequestDto dto) {
        if (users.existsByEmail(dto.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        }
        UserAccount user = UserAccount.builder()
                .email(dto.email())
                .passwordHash(passwordEncoder.encode(dto.password()))
                .role(dto.role().toUpperCase())
                .status("ACTIVE")
                .build();
        users.save(user);
        return issueTokens(user);
    }

    public AuthResponseDto login(LoginRequestDto dto) {
        authManager.authenticate(new UsernamePasswordAuthenticationToken(dto.email(), dto.password()));
        UserAccount user = users.findByEmail(dto.email())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        user.setLastLoginAt(LocalDateTime.now());
        users.save(user);
        return issueTokens(user);
    }

    @Transactional
    public AuthResponseDto refresh(String rawRefreshToken) {
        if (!jwtService.isValid(rawRefreshToken)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }
        String subject = jwtService.extractSubject(rawRefreshToken);
        UserAccount user = users.findByEmail(subject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        String hash = tokenHash.hash(rawRefreshToken);
        RefreshToken stored = refreshRepo.findByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token not recognized"));

        if (stored.isRevoked() || stored.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token expired or revoked");
        }

        // Rotate: revoke the presented token and link it to its replacement, then issue a new
        // pair. Reuse of the old (now revoked) token is therefore detectable.
        stored.setRevoked(true);
        String newAccess  = jwtService.generateAccessToken(subject, user.getRole());
        String newRefresh = jwtService.generateRefreshToken(subject);
        stored.setReplacedBy(tokenHash.hash(newRefresh));
        refreshRepo.save(stored);
        refreshRepo.save(RefreshToken.builder()
                .subject(subject)
                .tokenHash(tokenHash.hash(newRefresh))
                .expiresAt(LocalDateTime.now().plusDays(14))
                .build());
        return new AuthResponseDto(newAccess, newRefresh, "Bearer");
    }

    public void logout(String bearerToken) {
        if (bearerToken == null || !bearerToken.startsWith("Bearer ")) return;
        String token = bearerToken.substring(7);
        if (!jwtService.isValid(token)) return;

        // Blacklist only for the token's remaining lifetime — once it would expire anyway,
        // the Redis entry can drop, keeping the blacklist bounded.
        Date expiry = jwtService.getExpiration(token);
        long ttlMs = expiry.getTime() - System.currentTimeMillis();
        if (ttlMs > 0) {
            redisTemplate.opsForValue().set(
                    "jwt:blacklist:" + tokenHash.hash(token),
                    "1",
                    ttlMs,
                    TimeUnit.MILLISECONDS
            );
        }
    }
}
