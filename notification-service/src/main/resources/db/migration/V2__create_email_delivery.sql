CREATE TABLE email_delivery (
    id               UUID         PRIMARY KEY,
    notification_id  UUID         NOT NULL,
    type             VARCHAR(20)  NOT NULL,
    status           VARCHAR(30)  NOT NULL,
    due_at           TIMESTAMPTZ  NOT NULL,
    attempts         INTEGER      NOT NULL DEFAULT 0,
    last_error       VARCHAR(500),
    sent_at          TIMESTAMPTZ,
    lease_until      TIMESTAMPTZ,
    source_event_id  UUID,
    CONSTRAINT fk_email_delivery_notification
        FOREIGN KEY (notification_id) REFERENCES notification (id),
    CONSTRAINT uk_email_delivery_notification_type UNIQUE (notification_id, type),
    CONSTRAINT ck_email_delivery_type
        CHECK (type IN ('CONFIRMACAO', 'LEMBRETE', 'CANCELAMENTO')),
    CONSTRAINT ck_email_delivery_status
        CHECK (status IN ('PENDENTE', 'ENVIANDO', 'ENVIADO', 'AGUARDANDO_RETRY', 'FALHOU', 'DESCARTADO')),
    CONSTRAINT ck_email_delivery_attempts CHECK (attempts >= 0)
);

-- Busca do job de lembretes e de retomada de reservas vencidas.
CREATE INDEX idx_email_delivery_due ON email_delivery (type, status, due_at);
CREATE INDEX idx_email_delivery_lease ON email_delivery (status, lease_until);
