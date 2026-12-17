-- Boîte de réception persistante des événements entrants (ASP-ID-INC-10-007/008, WP-ID-024) :
-- réception durable avant traitement, déduplication par dedup_key, cycle RECEIVED->PROCESSED/FAILED.
-- Migration EXPAND_CONTRACT ; les migrations V1..V11 restent inchangées.

CREATE TABLE inbox_event (
    id UUID PRIMARY KEY,
    dedup_key VARCHAR(200) NOT NULL,
    source VARCHAR(30) NOT NULL,
    event_type VARCHAR(60),
    status VARCHAR(20) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    last_error_code VARCHAR(100),
    last_error_message VARCHAR(500),
    received_at TIMESTAMPTZ NOT NULL,
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_inbox_event_dedup_key UNIQUE (dedup_key),
    CONSTRAINT chk_inbox_event_status CHECK (
        status IN ('RECEIVED', 'PROCESSED', 'FAILED')
    ),
    CONSTRAINT chk_inbox_event_attempt_count CHECK (attempt_count >= 0)
);

CREATE INDEX idx_inbox_event_status_received
    ON inbox_event (status, received_at);
