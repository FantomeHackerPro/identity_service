-- WP-ID-030 / ASP-ID-INC-10-014 : watermark d'ordonnancement par session.
-- last_event_at = occurredAt du dernier événement appliqué à la projection ;
-- un événement plus ancien n'écrase jamais un état plus récent (RG-ID-INC-10-008).
-- EXPAND_CONTRACT : colonne nullable, aucune réécriture de données existante.

ALTER TABLE user_session
    ADD COLUMN last_event_at TIMESTAMPTZ;
