CREATE TABLE users (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    email               VARCHAR(255)    NOT NULL UNIQUE,
    password_hash       VARCHAR(255)    NOT NULL,
    role                VARCHAR(50)     NOT NULL,
    status              VARCHAR(50)     NOT NULL DEFAULT 'ACTIVE',
    doctor_id           BIGINT,
    patient_id          BIGINT,
    locked              BOOLEAN         NOT NULL DEFAULT FALSE,
    last_login_at       DATETIME,
    password_changed_at DATETIME,
    created_at          DATETIME        NOT NULL,
    updated_at          DATETIME        NOT NULL
);

CREATE TABLE refresh_tokens (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    subject      VARCHAR(255)    NOT NULL,
    token_hash   VARCHAR(512)    NOT NULL UNIQUE,
    expires_at   DATETIME        NOT NULL,
    revoked      BOOLEAN         NOT NULL DEFAULT FALSE,
    replaced_by  VARCHAR(512)
);

CREATE TABLE password_reset_tokens (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT          NOT NULL,
    token_hash  VARCHAR(512)    NOT NULL UNIQUE,
    expires_at  DATETIME        NOT NULL,
    used        BOOLEAN         NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
