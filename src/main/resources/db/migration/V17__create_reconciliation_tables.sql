-- LOT-ID-11 / INC-11 : moteur de réconciliation Identity ↔ Keycloak (ASP-ID-INC-11-001..014)
-- EXPAND_CONTRACT : deux tables dédiées, aucune modification des tables existantes.
-- Valeurs persistées assainies (jamais de secret, token ou donnée d'authentification).

CREATE TABLE reconciliation_run (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    run_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'RUNNING',
    triggered_by VARCHAR(200),
    window_start TIMESTAMPTZ,
    window_end TIMESTAMPTZ,
    identities_scanned INTEGER NOT NULL DEFAULT 0,
    divergences_detected INTEGER NOT NULL DEFAULT 0,
    divergences_auto_resolved INTEGER NOT NULL DEFAULT 0,
    divergences_pending_human INTEGER NOT NULL DEFAULT 0,
    divergences_escalated INTEGER NOT NULL DEFAULT 0,
    divergences_blocked INTEGER NOT NULL DEFAULT 0,
    error_message TEXT,
    started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_reconciliation_run_type CHECK (run_type IN ('INCREMENTAL', 'FULL', 'TARGETED')),
    CONSTRAINT chk_reconciliation_run_status CHECK (status IN ('RUNNING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_reconciliation_run_counters CHECK (
        identities_scanned >= 0
        AND divergences_detected >= 0
        AND divergences_auto_resolved >= 0
        AND divergences_pending_human >= 0
        AND divergences_escalated >= 0
        AND divergences_blocked >= 0
    )
);

CREATE INDEX idx_reconciliation_run_started_at ON reconciliation_run (started_at DESC);
CREATE INDEX idx_reconciliation_run_status ON reconciliation_run (status);

CREATE TABLE reconciliation_divergence (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id UUID NOT NULL REFERENCES reconciliation_run (id) ON DELETE CASCADE,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    attribute VARCHAR(60) NOT NULL,
    local_value TEXT,
    remote_value TEXT,
    severity VARCHAR(10) NOT NULL,
    policy VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    resolution VARCHAR(40),
    resolution_note TEXT,
    resolved_by VARCHAR(200),
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reconciliation_divergence_run_attr UNIQUE (run_id, user_identity_id, attribute),
    CONSTRAINT chk_reconciliation_divergence_severity CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    CONSTRAINT chk_reconciliation_divergence_status CHECK (
        status IN ('OPEN', 'AUTO_RESOLVED', 'AUTO_FIX_FAILED', 'PENDING_HUMAN', 'ESCALATED', 'BLOCKED', 'RESOLVED')
    )
);

CREATE INDEX idx_reconciliation_divergence_status ON reconciliation_divergence (status);
CREATE INDEX idx_reconciliation_divergence_run ON reconciliation_divergence (run_id);
CREATE INDEX idx_reconciliation_divergence_identity ON reconciliation_divergence (user_identity_id);
