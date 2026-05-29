package com.patienttracker.doctor.web.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body for creating/updating a doctor. Only {@code name} is required; on update, null
 * fields are left unchanged. {@code approved} is optional — it lets an admin create an
 * already-approved doctor, otherwise approval happens via the admin workflow.
 */
public record DoctorDto(
        @NotBlank String name,
        String speciality,
        String hospital,
        String address,
        String phone,
        String gender,
        Boolean approved
) {}
