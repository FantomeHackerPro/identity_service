-- Append-only integrity for audit_entry (ASP-ID-INC-19-033, WP-ID-068).
-- UPDATE is always forbidden. DELETE is allowed only inside the retention purge
-- transaction, which sets the transaction-local GUC "aspen.audit_purge = 'on'"
-- (AuditServiceProvider.purgeExpiredEntries). Any other DELETE — application bug,
-- SQL injection, manual mistake — is rejected by the database itself.

CREATE OR REPLACE FUNCTION audit_entry_guard()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        RAISE EXCEPTION 'audit_entry is append-only: UPDATE forbidden (id=%)', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;

    IF current_setting('aspen.audit_purge', true) IS DISTINCT FROM 'on' THEN
        RAISE EXCEPTION
            'audit_entry delete forbidden outside retention purge (id=%)', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;

    RETURN OLD;
END;
$$;

CREATE TRIGGER trg_audit_entry_append_only
    BEFORE UPDATE OR DELETE ON audit_entry
    FOR EACH ROW EXECUTE FUNCTION audit_entry_guard();
