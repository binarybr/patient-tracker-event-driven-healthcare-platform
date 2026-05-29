package com.patienttracker.auth.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Login payload: the email/password pair authenticated against the stored BCrypt hash. */
public record LoginRequestDto(
        @NotBlank @Email String email,
        @NotBlank String password
) {}
