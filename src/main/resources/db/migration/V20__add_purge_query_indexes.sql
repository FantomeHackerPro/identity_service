-- Index des requêtes de purge planifiées (ASP-ID-INC-20-040, WP-ID-078) :
-- audit_entry.created_at, account_operation terminaux par updated_at et
-- inbox_event PROCESSED par processed_at n'avaient aucun index exploitable
-- (l'index audit existant mène par target_type/target_id ; l'index partiel
-- inbox V18 ne couvre que RECEIVED/FAILED). Migration EXPAND_CONTRACT additive.

CREATE INDEX idx_audit_entry_created_at
    ON audit_entry (created_at);

CREATE INDEX idx_account_operation_terminal_updated
    ON account_operation (updated_at)
    WHERE status IN ('COMPLETED', 'CANCELLED');

CREATE INDEX idx_inbox_event_processed_at
    ON inbox_event (processed_at)
    WHERE status = 'PROCESSED';
