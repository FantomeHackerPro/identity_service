-- Migration I1 : Création de la table user_identity (PRD §23 et §25)
-- keycloak_user_id est nullable jusqu'à la liaison Keycloak (I2), tout en restant unique lorsqu'il est renseigné.

CREATE TABLE user_identity (
    id UUID PRIMARY KEY,
    keycloak_user_id VARCHAR(100) UNIQUE,
    email VARCHAR(320) NOT NULL UNIQUE,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    phone_number VARCHAR(30),
    status VARCHAR(30) NOT NULL,
    account_type VARCHAR(30) NOT NULL DEFAULT 'STANDARD',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ,
    anonymized_at TIMESTAMPTZ,
    CONSTRAINT chk_user_identity_status CHECK (
        status IN ('PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'DISABLED', 'DELETED', 'ANONYMIZED')
    ),
    CONSTRAINT chk_user_identity_account_type CHECK (
        account_type IN ('STANDARD', 'ADMIN')
    ),
    CONSTRAINT chk_user_identity_email_normalized CHECK (
        email = LOWER(BTRIM(email))
    )
);

CREATE INDEX idx_user_identity_status ON user_identity (status);
CREATE INDEX idx_user_identity_created_at ON user_identity (created_at);
