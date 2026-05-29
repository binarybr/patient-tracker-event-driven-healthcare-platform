package com.patienttracker.auth.web.dto;

import jakarta.validation.constraints.NotBlank;

/** Body for the refresh endpoint: the current refresh token to be validated and rotated. */
public record RefreshRequestDto(@NotBlank String refreshToken) {}
