package com.patienttracker.appointment.domain;

/**
 * Appointment lifecycle states. New appointments start {@code SCHEDULED}; from there they move
 * to a terminal {@code COMPLETED} or {@code CANCELLED} (the two terminal states are mutually
 * exclusive — see the transition guards in {@code AppointmentService}).
 */
public enum AppointmentStatus {
    SCHEDULED,
    COMPLETED,
    CANCELLED
}
