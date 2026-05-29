CREATE TABLE patients (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(255)    NOT NULL,
    date_of_birth DATE,
    address       VARCHAR(500),
    phone         VARCHAR(50),
    gender        VARCHAR(20),
    deleted       BOOLEAN         NOT NULL DEFAULT FALSE,
    created_at    DATETIME        NOT NULL,
    updated_at    DATETIME        NOT NULL
);
