-- ASP-ID-INC-12-005 : distinguer « terminée » (fin naturelle, ex. LOGOUT Keycloak)
-- de « révoquée » (action administrative/Security). EXPAND_CONTRACT : la contrainte
-- CHECK est élargie, les lignes existantes restent valides.
ALTER TABLE user_session DROP CONSTRAINT chk_user_session_status;
ALTER TABLE user_session
    ADD CONSTRAINT chk_user_session_status
    CHECK (status IN ('ACTIVE', 'EXPIRED', 'REVOKED', 'TERMINATED', 'UNKNOWN'));
