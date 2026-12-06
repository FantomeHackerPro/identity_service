-- Migration I7 : Création des tables user_session et session_event (PRD Nouvelles Fonctionnalités §5.3, DEC-MOD-01)

CREATE TABLE user_session (
    id UUID PRIMARY KEY,
    keycloak_session_id VARCHAR(150) NOT NULL UNIQUE,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    started_at TIMESTAMPTZ NOT NULL,
    last_seen_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL,
    client_id VARCHAR(150),
    ip_address INET,
    user_agent VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_user_session_status CHECK (
        status IN ('ACTIVE', 'EXPIRED', 'REVOKED', 'UNKNOWN')
    )
);

CREATE INDEX idx_user_session_identity_status_seen
    ON user_session (user_identity_id, status, last_seen_at);

CREATE INDEX idx_user_session_ended_at
    ON user_session (ended_at);

CREATE TABLE session_event (
    id UUID PRIMARY KEY,
    session_id UUID REFERENCES user_session (id) ON DELETE SET NULL,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    external_event_id VARCHAR(200) UNIQUE,
    event_type VARCHAR(40) NOT NULL,
    result VARCHAR(20) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    source VARCHAR(30) NOT NULL,
    actor_identity_id UUID,
    ip_address INET,
    user_agent VARCHAR(500),
    correlation_id VARCHAR(100),
    metadata JSONB,
    CONSTRAINT chk_session_event_result CHECK (
        result IN ('SUCCESS', 'FAILURE', 'UNKNOWN')
    ),
    CONSTRAINT chk_session_event_source CHECK (
        source IN ('KEYCLOAK', 'IDENTITY_SERVICE', 'ADMIN_ACTION', 'SYSTEM')
    )
);

CREATE INDEX idx_session_event_identity_occurred
    ON session_event (user_identity_id, occurred_at);

CREATE INDEX idx_session_event_occurred_at
    ON session_event (occurred_at);
