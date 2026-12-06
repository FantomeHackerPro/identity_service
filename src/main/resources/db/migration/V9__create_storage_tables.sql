-- Migration I10 : Création de profile_file et extension des contraintes account_operation pour Object Storage (PRD §7.1, AGENTS §2, DEC-STO-01/02)

CREATE TABLE profile_file (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    category VARCHAR(40) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    object_key VARCHAR(500) NOT NULL UNIQUE,
    content_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL,
    checksum VARCHAR(128),
    status VARCHAR(20) NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    idempotency_key VARCHAR(150) UNIQUE,
    request_hash VARCHAR(64),
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_profile_file_category CHECK (
        category IN ('AVATAR', 'CERTIFICATION_PROOF', 'EDUCATION_PROOF', 'RESUME', 'OTHER')
    ),
    CONSTRAINT chk_profile_file_size CHECK (size_bytes > 0),
    CONSTRAINT chk_profile_file_status CHECK (
        status IN ('INITIATED', 'UPLOADED', 'VERIFIED', 'AVAILABLE', 'REJECTED', 'DELETED', 'FAILED')
    ),
    CONSTRAINT chk_profile_file_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_profile_file_identity_deleted_cat
    ON profile_file (user_identity_id, deleted_at, category);

CREATE INDEX idx_profile_file_status_expires
    ON profile_file (status, expires_at);

ALTER TABLE account_operation
    DROP CONSTRAINT chk_account_operation_type;

ALTER TABLE account_operation
    ADD CONSTRAINT chk_account_operation_type CHECK (
        operation_type IN (
            'CREATE_IDENTITY', 'LINK_KEYCLOAK', 'VERIFY_EMAIL_SYNC', 'CHANGE_EMAIL',
            'REVOKE_SESSIONS', 'DISABLE_KEYCLOAK', 'ENABLE_KEYCLOAK',
            'FILE_UPLOAD_INIT', 'FILE_DELETE'
        )
    );

ALTER TABLE account_operation
    DROP CONSTRAINT chk_account_operation_target;

ALTER TABLE account_operation
    ADD CONSTRAINT chk_account_operation_target CHECK (
        target_system IN ('KEYCLOAK', 'SECURITY_SERVICE', 'PROJECT_SERVICE', 'OBJECT_STORAGE')
    );
