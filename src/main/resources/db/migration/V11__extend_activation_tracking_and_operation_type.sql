-- Parcours d'activation des comptes (ASP-ID-INC-07-011..015) :
-- suivi du dernier envoi du lien d'activation (renvoi sécurisé) et type d'opération RESEND_ACTIVATION.
-- Migration EXPAND_CONTRACT ; les migrations V1..V10 restent inchangées.

ALTER TABLE user_identity
    ADD COLUMN activation_last_sent_at TIMESTAMPTZ;

ALTER TABLE account_operation
    DROP CONSTRAINT chk_account_operation_type;

ALTER TABLE account_operation
    ADD CONSTRAINT chk_account_operation_type CHECK (
        operation_type IN (
            'CREATE_IDENTITY', 'LINK_KEYCLOAK', 'VERIFY_EMAIL_SYNC', 'CHANGE_EMAIL',
            'REVOKE_SESSIONS', 'DISABLE_KEYCLOAK', 'ENABLE_KEYCLOAK',
            'FILE_UPLOAD_INIT', 'FILE_DELETE', 'RESEND_ACTIVATION'
        )
    );
