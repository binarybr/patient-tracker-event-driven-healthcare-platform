CREATE TABLE doctors (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(255)    NOT NULL,
    speciality  VARCHAR(255),
    hospital    VARCHAR(255),
    address     VARCHAR(500),
    phone       VARCHAR(50),
    gender      VARCHAR(20),
    approved    BOOLEAN         NOT NULL DEFAULT FALSE,
    deleted     BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at  DATETIME        NOT NULL,
    updated_at  DATETIME        NOT NULL
);

CREATE TABLE doctor_availability (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    doctor_id    BIGINT          NOT NULL,
    day_of_week  VARCHAR(20)     NOT NULL,
    start_time   TIME            NOT NULL,
    end_time     TIME            NOT NULL,
    active       BOOLEAN         NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_avail_doctor FOREIGN KEY (doctor_id) REFERENCES doctors (id) ON DELETE CASCADE
);
