package fr.ece.identity_service.integration.security;

/**
 * Catalogue unique des codes de permission transmis au Security Service dans le champ {@code
 * action} ([HYPOTHÈSE OPEN-05]).
 *
 * <p>Source de vérité pour l'application ; ces codes sont transmis <b>tels quels</b> et restent
 * alignés sur {@code docs/contrats/security-service.md} (`DEC-CROSS-01`) et {@code DEC-INT-SEC-02}.
 * Ils sont référencés depuis les {@code @PreAuthorize} via SpEL ({@code T(PermissionCode).CODE})
 * afin qu'un alignement sur le catalogue réel du Security Service ne se fasse qu'ici.
 *
 * <p>Les libellés ci-dessous sont des codes <b>à confirmer</b> avec le catalogue réel : ils ne
 * proviennent pas d'un contrat OpenAPI attesté (PRD §8.1, §9.1).
 */
public final class PermissionCode {

  private PermissionCode() {}

  // --- Module Identity (I0–I6) ---
  public static final String USER_CREATE = "USER_CREATE";
  public static final String USER_READ = "USER_READ";
  public static final String USER_LIST = "USER_LIST";
  public static final String USER_SUSPEND = "USER_SUSPEND";
  public static final String USER_ENABLE = "USER_ENABLE";
  public static final String USER_DISABLE = "USER_DISABLE";
  public static final String USER_DELETE = "USER_DELETE";
  public static final String ACCOUNT_OPERATION_READ = "ACCOUNT_OPERATION_READ";
  public static final String ACCOUNT_OPERATION_RETRY = "ACCOUNT_OPERATION_RETRY";

  // --- Module Session (I7) ---
  public static final String SESSION_READ_OWN = "SESSION_READ_OWN";
  public static final String SESSION_HISTORY_READ_OWN = "SESSION_HISTORY_READ_OWN";
  public static final String SESSION_REVOKE_OWN = "SESSION_REVOKE_OWN";
  public static final String SESSION_READ_USER = "SESSION_READ_USER";
  public static final String SESSION_HISTORY_READ_USER = "SESSION_HISTORY_READ_USER";
  public static final String SESSION_REVOKE_USER = "SESSION_REVOKE_USER";
  public static final String SESSION_REVOKE_ALL_USER = "SESSION_REVOKE_ALL_USER";

  // --- Module Preferences (I8) ---
  public static final String PREFERENCES_READ_OWN = "PREFERENCES_READ_OWN";
  public static final String PREFERENCES_WRITE_OWN = "PREFERENCES_WRITE_OWN";
  public static final String PREFERENCES_READ_USER = "PREFERENCES_READ_USER";

  // --- Module Professional (I9) ---
  public static final String PROFESSIONAL_READ_OWN = "PROFESSIONAL_READ_OWN";
  public static final String PROFESSIONAL_WRITE_OWN = "PROFESSIONAL_WRITE_OWN";
  public static final String CERTIFICATION_VERIFY = "CERTIFICATION_VERIFY";

  // --- Module Storage (I10) ---
  public static final String STORAGE_READ_OWN = "STORAGE_READ_OWN";
  public static final String STORAGE_WRITE_OWN = "STORAGE_WRITE_OWN";
  public static final String STORAGE_DELETE_OWN = "STORAGE_DELETE_OWN";
  public static final String STORAGE_READ_USER = "STORAGE_READ_USER";
  public static final String STORAGE_DELETE_USER = "STORAGE_DELETE_USER";

  // --- Module Directory (I11) ---
  public static final String DIRECTORY_SEARCH = "DIRECTORY_SEARCH";
  public static final String DIRECTORY_READ = "DIRECTORY_READ";
  public static final String DIRECTORY_SEARCH_BY_EMAIL = "DIRECTORY_SEARCH_BY_EMAIL";
  public static final String DIRECTORY_ADMIN_SEARCH = "DIRECTORY_ADMIN_SEARCH";
}
