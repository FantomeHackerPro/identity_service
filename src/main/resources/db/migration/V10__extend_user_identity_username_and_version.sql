-- EXPAND_CONTRACT (INC-02 / WP-ID-015 & WP-ID-016) : introduire un username indépendant de l'email
-- et un verrou optimiste sur user_identity. Les migrations V1..V9 restent inchangées.

ALTER TABLE user_identity ADD COLUMN username VARCHAR(64);
ALTER TABLE user_identity ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Backfill des identités existantes : username dérivé de la partie locale de l'email normalisé,
-- nettoyé du charset autorisé [a-z0-9._-], démarrant par un caractère alphanumérique,
-- complété si trop court et borné à 64 caractères.
WITH normalized AS (
    SELECT id,
           created_at,
           regexp_replace(split_part(email, '@', 1), '[^a-z0-9._-]', '', 'g') AS raw_local
    FROM user_identity
),
cleaned AS (
    SELECT id,
           created_at,
           substr(regexp_replace(raw_local, '^[^a-z0-9]+', ''), 1, 64) AS raw_base
    FROM normalized
),
based AS (
    SELECT id,
           created_at,
           CASE
               WHEN raw_base IS NULL OR raw_base = '' THEN 'user'
               WHEN length(raw_base) < 3 THEN substr('user' || raw_base, 1, 64)
               ELSE raw_base
           END AS base
    FROM cleaned
),
candidates AS (
    SELECT id,
           created_at,
           base,
           row_number() OVER (PARTITION BY base ORDER BY created_at, id) AS rn
    FROM based
)
UPDATE user_identity u
SET username = CASE
                   WHEN c.rn = 1 THEN c.base
                   ELSE substr(c.base, 1, 50) || '-' || substr(replace(c.id::text, '-', ''), 1, 8)
               END
FROM candidates c
WHERE u.id = c.id;

ALTER TABLE user_identity ALTER COLUMN username SET NOT NULL;

ALTER TABLE user_identity ADD CONSTRAINT uq_user_identity_username UNIQUE (username);
ALTER TABLE user_identity
    ADD CONSTRAINT chk_user_identity_username_normalized CHECK (username = LOWER(BTRIM(username)));
ALTER TABLE user_identity
    ADD CONSTRAINT chk_user_identity_username_format CHECK (username ~ '^[a-z0-9][a-z0-9._-]{2,63}$');
