package com.patienttracker.caseservice.web.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request body for creating/updating a case. {@code patientId} and {@code doctorId} are required
 * (the case must be tied to both); the clinical fields are optional and, on update, null values
 * leave the existing content unchanged.
 */
public record CaseDto(
        @NotNull Long patientId,
        @NotNull Long doctorId,
        String title,
        String diagnosis,
        String symptoms,
        String medicines
) {}
