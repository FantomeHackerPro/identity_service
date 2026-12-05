-- Migration I2 : Création des tables account_lifecycle_history et account_operation (PRD §23 et §25)

CREATE TABLE account_lifecycle_history (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES user_identity (id),
    previous_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    reason VARCHAR(500),
    changed_by VARCHAR(150) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL,
    correlation_id VARCHAR(100),
    CONSTRAINT chk_lifecycle_previous_status CHECK (
        previous_status IS NULL OR previous_status IN (
            'PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'DISABLED', 'DELETED', 'ANONYMIZED'
        )
    ),
    CONSTRAINT chk_lifecycle_new_status CHECK (
        new_status IN (
            'PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'DISABLED', 'DELETED', 'ANONYMIZED'
        )
    )
);

CREATE INDEX idx_account_lifecycle_history_user_changed
    ON account_lifecycle_history (user_id, changed_at);

CREATE TABLE account_operation (
    id UUID PRIMARY KEY,
    user_id UUID REFERENCES user_identity (id),
    operation_type VARCHAR(60) NOT NULL,
    target_system VARCHAR(60) NOT NULL,
    status VARCHAR(20) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    idempotency_key VARCHAR(150) NOT NULL,
    request_hash VARCHAR(64),
    correlation_id VARCHAR(100),
    last_error_code VARCHAR(100),
    last_error_message VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    next_retry_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_account_operation_attempt_count CHECK (attempt_count >= 0),
    CONSTRAINT chk_account_operation_type CHECK (
        operation_type IN (
            'CREATE_IDENTITY', 'LINK_KEYCLOAK', 'VERIFY_EMAIL_SYNC',
            'REVOKE_SESSIONS', 'DISABLE_KEYCLOAK', 'ENABLE_KEYCLOAK'
        )
    ),
    CONSTRAINT chk_account_operation_target CHECK (
        target_system IN ('KEYCLOAK', 'SECURITY_SERVICE', 'PROJECT_SERVICE')
    ),
    CONSTRAINT chk_account_operation_status CHECK (
        status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'CANCELLED')
    ),
    CONSTRAINT uq_account_operation_type_idempotency UNIQUE (operation_type, idempotency_key)
);

CREATE INDEX idx_account_operation_status_retry
    ON account_operation (status, next_retry_at);
