package com.patienttracker.auth.web.dto;

/**
 * Admin update of another user's account. Every field is optional — only non-null values are
 * applied — so it doubles as a partial update for role, status, lock state, and profile links.
 */
public record UpdateUserRequestDto(String role, String status, Boolean locked, Long doctorId, Long patientId) {}
