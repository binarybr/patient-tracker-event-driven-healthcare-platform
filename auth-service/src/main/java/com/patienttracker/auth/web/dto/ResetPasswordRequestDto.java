package com.patienttracker.auth.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Completes a forgot-password flow: the emailed reset {@code token} plus the new password
 * (min 8 chars). The token is validated for expiry/single-use before the change is applied.
 */
public record ResetPasswordRequestDto(
        @NotBlank String token,
        @NotBlank @Size(min = 8) String newPassword
) {}
