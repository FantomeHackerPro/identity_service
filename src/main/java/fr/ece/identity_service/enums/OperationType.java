package fr.ece.identity_service.enums;

/** Types d'opérations interservices suivies dans {@code account_operation}. */
public enum OperationType {
  CREATE_IDENTITY,
  LINK_KEYCLOAK,
  VERIFY_EMAIL_SYNC,
  CHANGE_EMAIL,
  REVOKE_SESSIONS,
  DISABLE_KEYCLOAK,
  ENABLE_KEYCLOAK,
  FILE_UPLOAD_INIT,
  FILE_DELETE,
  RESEND_ACTIVATION
}
