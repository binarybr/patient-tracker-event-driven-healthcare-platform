package com.patienttracker.auth.web.dto;

/**
 * Links the calling account to its profile in another service by id. A DOCTOR sets
 * {@code doctorId}, a PATIENT sets {@code patientId}; whichever is provided is applied.
 */
public record LinkProfileRequestDto(Long doctorId, Long patientId) {}
