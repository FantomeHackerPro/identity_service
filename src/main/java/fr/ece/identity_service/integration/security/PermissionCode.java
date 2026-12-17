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
  public static final String USER_CREATE = "USER_CREATE";
  public static final String USER_READ = "USER_READ";
  public static final String USER_LIST = "USER_LIST";
  public static final String USER_SUSPEND = "USER_SUSPEND";
  public static final String USER_ENABLE = "USER_ENABLE";
  public static final String USER_DISABLE = "USER_DISABLE";
  public static final String USER_DELETE = "USER_DELETE";
  public static final String ACCOUNT_OPERATION_READ = "ACCOUNT_OPERATION_READ";
  public static final String ACCOUNT_OPERATION_RETRY = "ACCOUNT_OPERATION_RETRY";
  public static final String RECONCILIATION_READ = "RECONCILIATION_READ";
  public static final String RECONCILIATION_RUN = "RECONCILIATION_RUN";
  public static final String RECONCILIATION_RESOLVE = "RECONCILIATION_RESOLVE";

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
