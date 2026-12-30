CREATE TABLE notification (
    id                   UUID         PRIMARY KEY,
    appointment_id       UUID         NOT NULL,
    starts_at            TIMESTAMPTZ  NOT NULL,
    appointment_status   VARCHAR(30)  NOT NULL,
    patient_name         VARCHAR(255) NOT NULL,
    patient_email        VARCHAR(255) NOT NULL,
    beneficiary_name     VARCHAR(255),
    doctor_name          VARCHAR(255),
    unit_name            VARCHAR(255),
    unit_address         VARCHAR(500),
    unit_contact_email   VARCHAR(255),
    confirmation_status  VARCHAR(20)  NOT NULL,
    aborted_by           VARCHAR(20),
    responded_at         TIMESTAMPTZ,
    last_event_at        TIMESTAMPTZ  NOT NULL,
    correlation_id       VARCHAR(100),
    version              BIGINT       NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ  NOT NULL,
    updated_at           TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uk_notification_appointment UNIQUE (appointment_id),
    CONSTRAINT ck_notification_confirmation_status
        CHECK (confirmation_status IN ('PENDENTE', 'CONFIRMADA', 'ABORTADA')),
    CONSTRAINT ck_notification_aborted_by
        CHECK (aborted_by IN ('PACIENTE', 'SCHEDULING')),
    CONSTRAINT ck_notification_aborted_by_consistency
        CHECK ((confirmation_status = 'ABORTADA') = (aborted_by IS NOT NULL))
);
