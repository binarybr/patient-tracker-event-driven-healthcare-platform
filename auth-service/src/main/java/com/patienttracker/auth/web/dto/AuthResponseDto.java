package com.patienttracker.auth.web.dto;

/**
 * Response from login/register/refresh: the short-lived {@code accessToken} for API calls, the
 * {@code refreshToken} used to obtain a new pair, and {@code tokenType} (always "Bearer").
 */
public record AuthResponseDto(String accessToken, String refreshToken, String tokenType) {}
