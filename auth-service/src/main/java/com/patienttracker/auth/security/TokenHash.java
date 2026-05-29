package com.patienttracker.auth.security;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * SHA-256 hashing for tokens. Refresh tokens, reset tokens, and the logout blacklist all store
 * a hash rather than the raw token, so a database/Redis leak doesn't expose usable credentials.
 * The same scheme is mirrored in the gateway so blacklist keys line up.
 */
@Component
public class TokenHash {

    public String hash(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
