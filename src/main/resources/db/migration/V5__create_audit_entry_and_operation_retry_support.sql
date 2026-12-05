-- Migration I5 : Table audit_entry (PRD §23 et §25) et colonne target_status sur account_operation

CREATE TABLE audit_entry (
    id UUID PRIMARY KEY,
    actor_id VARCHAR(150) NOT NULL,
    actor_type VARCHAR(30) NOT NULL,
    action VARCHAR(100) NOT NULL,
    target_type VARCHAR(80) NOT NULL,
    target_id VARCHAR(150) NOT NULL,
    result VARCHAR(20) NOT NULL,
    reason VARCHAR(500),
    before_data JSONB,
    after_data JSONB,
    correlation_id VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_audit_entry_actor_type CHECK (
        actor_type IN ('USER', 'SERVICE', 'SYSTEM')
    ),
    CONSTRAINT chk_audit_entry_result CHECK (
        result IN ('SUCCESS', 'FAILURE')
    )
);

CREATE INDEX idx_audit_entry_target_created
    ON audit_entry (target_type, target_id, created_at);

ALTER TABLE account_operation
    ADD COLUMN target_status VARCHAR(30);

ALTER TABLE account_operation
    ADD CONSTRAINT chk_account_operation_target_status CHECK (
        target_status IS NULL OR target_status IN (
            'PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'DISABLED', 'DELETED', 'ANONYMIZED'
        )
    );
