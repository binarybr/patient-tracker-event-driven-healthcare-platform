package com.patienttracker.patient.web.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;

/**
 * Request body for creating/updating a patient. Only {@code name} is required; on update,
 * null fields are treated as "leave unchanged" (see {@code PatientService.update}).
 */
public record PatientDto(
        @NotBlank String name,
        LocalDate dateOfBirth,
        String address,
        String phone,
        String gender
) {}
