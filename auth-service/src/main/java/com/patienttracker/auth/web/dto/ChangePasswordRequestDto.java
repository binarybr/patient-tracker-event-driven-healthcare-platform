package com.patienttracker.auth.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Self-service password change. The current password is required (re-verified before the change)
 * and the new one must be at least 8 chars.
 */
public record ChangePasswordRequestDto(
        @NotBlank String oldPassword,
        @NotBlank @Size(min = 8) String newPassword
) {}
