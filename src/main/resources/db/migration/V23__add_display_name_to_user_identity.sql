-- ID-S01 (PRD MVP 03) : nom d'affichage local auto-modifiable.
-- EXPAND_CONTRACT : colonne nullable ajoutée, les lignes existantes restent valides
-- (aucun backfill ; display_name NULL = nom d'affichage non personnalisé).
ALTER TABLE user_identity
    ADD COLUMN display_name VARCHAR(150);
