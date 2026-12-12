-- Création de la table user_contact, ajout de pending_email sur user_identity et de l'opération CHANGE_EMAIL

CREATE TABLE user_contact (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES user_identity (id),
    contact_type VARCHAR(30) NOT NULL,
    contact_value VARCHAR(320) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_user_contact_type CHECK (
        contact_type IN ('PHONE', 'ALTERNATE_EMAIL')
    ),
    CONSTRAINT uq_user_contact_user_type_value UNIQUE (user_id, contact_type, contact_value)
);

CREATE INDEX idx_user_contact_user_id ON user_contact (user_id);

ALTER TABLE user_identity
    ADD COLUMN pending_email VARCHAR(320);

ALTER TABLE user_identity
    ADD CONSTRAINT chk_user_identity_pending_email_normalized CHECK (
        pending_email IS NULL OR pending_email = LOWER(BTRIM(pending_email))
    );

ALTER TABLE account_operation
    DROP CONSTRAINT chk_account_operation_type;

ALTER TABLE account_operation
    ADD CONSTRAINT chk_account_operation_type CHECK (
        operation_type IN (
            'CREATE_IDENTITY', 'LINK_KEYCLOAK', 'VERIFY_EMAIL_SYNC', 'CHANGE_EMAIL',
            'REVOKE_SESSIONS', 'DISABLE_KEYCLOAK', 'ENABLE_KEYCLOAK'
        )
    );
