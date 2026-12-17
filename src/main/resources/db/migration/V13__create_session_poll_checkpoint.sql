-- Checkpoint persistant du polling des événements Keycloak (ASP-ID-INC-10-012/013, WP-ID-027) :
-- curseur durable par source, ne progresse qu'après persistance des événements de la fenêtre.
-- Migration EXPAND_CONTRACT ; les migrations V1..V12 restent inchangées.

CREATE TABLE session_poll_checkpoint (
    checkpoint_key VARCHAR(50) PRIMARY KEY,
    window_from DATE NOT NULL,
    window_to DATE NOT NULL,
    max_event_time TIMESTAMPTZ,
    events_seen BIGINT NOT NULL DEFAULT 0,
    scan_complete BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_session_poll_checkpoint_window CHECK (window_from <= window_to),
    CONSTRAINT chk_session_poll_checkpoint_events_seen CHECK (events_seen >= 0)
);
