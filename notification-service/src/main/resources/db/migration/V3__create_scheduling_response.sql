CREATE TABLE scheduling_response (
    id               UUID         PRIMARY KEY,
    notification_id  UUID         NOT NULL,
    response         VARCHAR(20)  NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    attempts         INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ  NOT NULL,
    lease_until      TIMESTAMPTZ,
    last_error       VARCHAR(500),
    delivered_at     TIMESTAMPTZ,
    CONSTRAINT fk_scheduling_response_notification
        FOREIGN KEY (notification_id) REFERENCES notification (id),
    CONSTRAINT uk_scheduling_response_notification UNIQUE (notification_id),
    CONSTRAINT ck_scheduling_response_response
        CHECK (response IN ('CONFIRMADO', 'CANCELADO')),
    CONSTRAINT ck_scheduling_response_status
        CHECK (status IN ('PENDENTE', 'ENTREGUE', 'RECUSADA', 'EXPIRADA')),
    CONSTRAINT ck_scheduling_response_attempts CHECK (attempts >= 0)
);

CREATE INDEX idx_scheduling_response_pending ON scheduling_response (status, next_attempt_at);
