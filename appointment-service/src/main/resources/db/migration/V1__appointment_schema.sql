CREATE TABLE appointments (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_id     BIGINT          NOT NULL,
    patient_id  BIGINT          NOT NULL,
    doctor_id   BIGINT          NOT NULL,
    appt_time   DATETIME        NOT NULL,
    status      VARCHAR(50)     NOT NULL DEFAULT 'SCHEDULED',
    created_at  DATETIME        NOT NULL,
    updated_at  DATETIME        NOT NULL,
    INDEX idx_patient (patient_id),
    INDEX idx_doctor  (doctor_id),
    INDEX idx_appt_time (appt_time)
);
