package com.patienttracker.auth.web.dto;

/**
 * Safe view of a user account for API responses. Deliberately omits the password hash and token
 * fields — only id, email, role, status, lock state, and profile links are exposed.
 */
public record UserResponseDto(
        Long id,
        String email,
        String role,
        String status,
        boolean locked,
        Long doctorId,
        Long patientId
) {}
