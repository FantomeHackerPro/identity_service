package fr.ece.identity_service.integration.security;

/**
 * Catalogue central des codes de permission transmis au Security Service dans le champ {@code
 * action}.
 *
 * <p>Ces codes sont transmis <b>tels quels</b> et regroupés ici afin que toute évolution du
 * catalogue ne se fasse qu'à un seul endroit. Ils sont référencés depuis les {@code @PreAuthorize}
 * via SpEL ({@code T(PermissionCode).CODE}).
 */
public final class PermissionCode {

  private PermissionCode() {}

  // --- Module Identity ---
  public static final String USER_CREATE = "identity.create";
  public static final String USER_READ = "identity.read";
  public static final String USER_LIST = "identity.list";
  public static final String USER_SUSPEND = "identity.suspend";
  public static final String USER_ENABLE = "identity.enable";
  public static final String USER_DISABLE = "identity.disable";
  public static final String USER_DELETE = "identity.delete";
  public static final String ACCOUNT_OPERATION_READ = "identity.operation.read";
  public static final String ACCOUNT_OPERATION_RETRY = "identity.operation.retry";
  public static final String RECONCILIATION_READ = "identity.reconciliation.read";
  public static final String RECONCILIATION_RUN = "identity.reconciliation.run";
  public static final String RECONCILIATION_RESOLVE = "identity.reconciliation.resolve";

  // --- Module Session ---
  public static final String SESSION_READ_OWN = "SESSION_READ_OWN";
  public static final String SESSION_HISTORY_READ_OWN = "SESSION_HISTORY_READ_OWN";
  public static final String SESSION_REVOKE_OWN = "SESSION_REVOKE_OWN";
  public static final String SESSION_READ_USER = "SESSION_READ_USER";
  public static final String SESSION_HISTORY_READ_USER = "SESSION_HISTORY_READ_USER";
  public static final String SESSION_REVOKE_USER = "SESSION_REVOKE_USER";
  public static final String SESSION_REVOKE_ALL_USER = "SESSION_REVOKE_ALL_USER";
  public static final String INBOX_EVENT_READ = "INBOX_EVENT_READ";
  public static final String INBOX_EVENT_RETRY = "INBOX_EVENT_RETRY";

  // --- Module Preferences ---
  public static final String PREFERENCES_READ_OWN = "PREFERENCES_READ_OWN";
  public static final String PREFERENCES_WRITE_OWN = "PREFERENCES_WRITE_OWN";
  public static final String PREFERENCES_READ_USER = "PREFERENCES_READ_USER";

  // --- Module Professional ---
  public static final String PROFESSIONAL_READ_OWN = "PROFESSIONAL_READ_OWN";
  public static final String PROFESSIONAL_WRITE_OWN = "PROFESSIONAL_WRITE_OWN";
  public static final String CERTIFICATION_VERIFY = "CERTIFICATION_VERIFY";

  // --- Module Storage ---
  public static final String STORAGE_READ_OWN = "STORAGE_READ_OWN";
  public static final String STORAGE_WRITE_OWN = "STORAGE_WRITE_OWN";
  public static final String STORAGE_DELETE_OWN = "STORAGE_DELETE_OWN";
  public static final String STORAGE_READ_USER = "STORAGE_READ_USER";
  public static final String STORAGE_DELETE_USER = "STORAGE_DELETE_USER";

  // --- Module Directory ---
  public static final String DIRECTORY_SEARCH = "DIRECTORY_SEARCH";
  public static final String DIRECTORY_READ = "DIRECTORY_READ";
  public static final String DIRECTORY_SEARCH_BY_EMAIL = "DIRECTORY_SEARCH_BY_EMAIL";
  public static final String DIRECTORY_ADMIN_SEARCH = "DIRECTORY_ADMIN_SEARCH";
}
