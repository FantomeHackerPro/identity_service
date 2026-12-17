-- Extension de la boîte de réception Inbox (ASP-ID-INC-10-016, WP-ID-031) :
-- snapshot normalisé de l'événement au moment de la réception, permettant
-- l'administration contrôlée (consultation + rejeu) des événements en échec
-- sans rappel Keycloak. Payload = champs normalisés sûrs (evenements-keycloak-v1.0,
-- aucun secret — RG-ID-INC-10-012). Nullable : les lignes antérieures restent
-- consultables mais non rejouables.
-- Migration EXPAND_CONTRACT ; les migrations V1..V14 restent inchangées.

ALTER TABLE inbox_event
    ADD COLUMN payload JSONB;
