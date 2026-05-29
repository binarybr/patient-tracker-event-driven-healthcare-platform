package com.patienttracker.appointment.web.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * Request body for booking an appointment. The case, patient, doctor, and time are all required;
 * {@code status} is optional and defaults to SCHEDULED when omitted (see {@code AppointmentService.create}).
 */
public record AppointmentDto(
        @NotNull Long caseId,
        @NotNull Long patientId,
        @NotNull Long doctorId,
        @NotNull LocalDateTime apptTime,
        String status
) {}
