ALTER TABLE appointments
    ADD COLUMN reminder_sent BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_reminder ON appointments (status, reminder_sent, appt_time);
