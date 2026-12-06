-- Migration I8 : Création des tables user_preferences et user_field_visibility (PRD Nouvelles Fonctionnalités §9.1, DEC-MOD-01, DEC-PRE-01)

CREATE TABLE user_preferences (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL UNIQUE REFERENCES user_identity (id),
    preferred_locale VARCHAR(20) NOT NULL,
    notification_settings JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE user_field_visibility (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    field_key VARCHAR(64) NOT NULL,
    visibility VARCHAR(20) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_user_field_visibility_identity_field UNIQUE (user_identity_id, field_key),
    CONSTRAINT chk_user_field_visibility_level CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_user_field_visibility_identity
    ON user_field_visibility (user_identity_id);
