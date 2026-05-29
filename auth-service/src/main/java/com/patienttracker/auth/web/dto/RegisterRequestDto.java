package com.patienttracker.auth.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Registration payload. Email must be valid and password at least 8 chars. {@code role} is
 * accepted as-is (ADMIN/DOCTOR/PATIENT) — note the endpoint does not restrict which role a
 * caller may self-assign, which is how the first admin is bootstrapped.
 */
public record RegisterRequestDto(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8) String password,
        @NotBlank String role
) {}
