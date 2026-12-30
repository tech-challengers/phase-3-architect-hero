CREATE TABLE processed_event (
    event_id        UUID         PRIMARY KEY,
    appointment_id  UUID         NOT NULL,
    processed_at    TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_processed_event_appointment ON processed_event (appointment_id);
