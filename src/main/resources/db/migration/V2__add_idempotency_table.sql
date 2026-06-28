CREATE TABLE idempotency_record (
    id UUID PRIMARY KEY,
    idempotency_key VARCHAR(128) NOT NULL,
    operation VARCHAR(64) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    response_status INTEGER,
    response_body TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_idempotency_key_operation UNIQUE (idempotency_key, operation)
);

CREATE INDEX idx_idempotency_record_status ON idempotency_record(status);
CREATE INDEX idx_idempotency_record_created_at ON idempotency_record(created_at);

