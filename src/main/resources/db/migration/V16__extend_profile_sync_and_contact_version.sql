-- Extension profil attributs (ASP-ID-INC-08-004/008..013, WP-ID-019, LOT-ID-08) :
-- 1) état de synchronisation Keycloak consultable sur user_identity
--    (répliques firstName/lastName post-provisionnement, ASP-ID-INC-08-008/013) ;
-- 2) contrôle de concurrence optimiste sur user_contact (ASP-ID-INC-08-012) ;
-- 3) harmonisation des validations Identity/PostgreSQL (ASP-ID-INC-08-004/009) :
--    contraintes CHECK alignées sur la normalisation ContactNormalizer
--    (téléphone « + » + chiffres, 6..15 chiffres ; noms sans espaces parasites ;
--    coordonnées user_contact normalisées par type).
-- Les valeurs existantes sont normalisées avant pose des CHECK (EXPAND_CONTRACT ;
-- V1..V15 restent inchangées).

ALTER TABLE user_identity
    ADD COLUMN keycloak_sync_status VARCHAR(20) NOT NULL DEFAULT 'SYNCED',
    ADD COLUMN keycloak_profile_synced_at TIMESTAMPTZ;

ALTER TABLE user_identity
    ADD CONSTRAINT chk_user_identity_keycloak_sync_status CHECK (
        keycloak_sync_status IN ('SYNCED', 'PENDING', 'FAILED')
    );

-- Normalisation des téléphones existants : « + » initial conservé, chiffres sinon.
UPDATE user_identity
SET phone_number =
    CASE
        WHEN phone_number LIKE '+%'
            THEN '+' || REGEXP_REPLACE(SUBSTRING(phone_number FROM 2), '[^0-9]', '', 'g')
        ELSE REGEXP_REPLACE(phone_number, '[^0-9]', '', 'g')
    END
WHERE phone_number IS NOT NULL;

UPDATE user_contact
SET contact_value =
    CASE
        WHEN contact_value LIKE '+%'
            THEN '+' || REGEXP_REPLACE(SUBSTRING(contact_value FROM 2), '[^0-9]', '', 'g')
        ELSE REGEXP_REPLACE(contact_value, '[^0-9]', '', 'g')
    END
WHERE contact_type = 'PHONE';

UPDATE user_contact
SET contact_value = LOWER(BTRIM(contact_value))
WHERE contact_type = 'ALTERNATE_EMAIL';

ALTER TABLE user_identity
    ADD CONSTRAINT chk_user_identity_names_normalized CHECK (
        first_name = BTRIM(first_name) AND first_name <> ''
        AND last_name = BTRIM(last_name) AND last_name <> ''
    ),
    ADD CONSTRAINT chk_user_identity_phone_normalized CHECK (
        phone_number IS NULL OR phone_number ~ '^\+?[0-9]{6,15}$'
    );

ALTER TABLE user_contact
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE user_contact
    ADD CONSTRAINT chk_user_contact_value_normalized CHECK (
        (contact_type = 'PHONE' AND contact_value ~ '^\+?[0-9]{6,15}$')
        OR (contact_type = 'ALTERNATE_EMAIL'
            AND contact_value = LOWER(BTRIM(contact_value))
            AND contact_value ~ '^[^@\s]+@[^@\s]+\.[^@\s]+$')
    );
