-- Backoff des reprises Inbox (ASP-ID-INC-10-009/010, phase reports INC-03) :
-- next_attempt_at planifie la prochaine tentative d'un événement RECEIVED/FAILED
-- par le worker dédié processDueInboxEvents ; index partiel borné aux statuts
-- éligibles. Nullable : les lignes existantes restent immédiatement éligibles.
-- Migration EXPAND_CONTRACT ; les migrations V1..V17 restent inchangées.

ALTER TABLE inbox_event
    ADD COLUMN next_attempt_at TIMESTAMPTZ;

CREATE INDEX idx_inbox_event_due_retry
    ON inbox_event (next_attempt_at)
    WHERE status IN ('RECEIVED', 'FAILED');
