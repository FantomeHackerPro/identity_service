-- ASP-ID-INC-13-014 / WP-ID-039 : expiration des demandes de changement d'email.
-- EXPAND_CONTRACT : colonne nullable ajoutée, les lignes existantes restent valides
-- (pending_email NULL ou posé sans échéance = pas de contrainte nouvelle sur l'existant).
ALTER TABLE user_identity
    ADD COLUMN pending_email_expires_at TIMESTAMPTZ;
