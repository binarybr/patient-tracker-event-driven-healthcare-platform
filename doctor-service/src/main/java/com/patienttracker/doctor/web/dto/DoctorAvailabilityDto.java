package com.patienttracker.doctor.web.dto;

import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * Request body for publishing a weekly availability slot. All fields are required: which
 * doctor, the day of week, and the start/end times of the window.
 */
public record DoctorAvailabilityDto(
        @NotNull Long doctorId,
        @NotNull DayOfWeek dayOfWeek,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime
) {}
