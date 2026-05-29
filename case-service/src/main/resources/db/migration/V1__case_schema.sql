CREATE TABLE medical_cases (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id  BIGINT          NOT NULL,
    doctor_id   BIGINT          NOT NULL,
    title       VARCHAR(255),
    diagnosis   TEXT,
    symptoms    TEXT,
    medicines   TEXT,
    status      VARCHAR(50)     NOT NULL DEFAULT 'OPEN',
    created_at  DATETIME        NOT NULL,
    updated_at  DATETIME        NOT NULL
);

CREATE TABLE medical_case_versions (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_id     BIGINT          NOT NULL,
    version     INT             NOT NULL,
    diagnosis   TEXT,
    symptoms    TEXT,
    medicines   TEXT,
    updated_at  DATETIME        NOT NULL,
    CONSTRAINT fk_mcv_case FOREIGN KEY (case_id) REFERENCES medical_cases (id) ON DELETE CASCADE,
    UNIQUE KEY uq_case_version (case_id, version)
);
