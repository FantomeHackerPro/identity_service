package fr.ece.identity_service.configs.security;

import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpMethod;

/**
 * Catalogue exhaustif et classifié des endpoints exposés par Identity Service ({@code
 * ASP-ID-INC-05-001}, {@code ASP-ID-INC-05-002}, {@code ASP-ID-INC-05-004}).
 *
 * <p>Toute nouvelle route REST non répertoriée ici échoue au contrôle automatisé de conformité
 * ({@code EndpointClassificationGateTest}, {@code CA-ID-INC-05-009}).
 */
public final class EndpointSecurityCatalog {

  private EndpointSecurityCatalog() {}

  public record EndpointEntry(
      HttpMethod method,
      String pathPattern,
      EndpointSecurityClassification classification,
      String requiredPolicyOrPermission,
      String ownerModule) {}

  /** Catalogue complet des 90 opérations REST métier/admin/internes par méthode HTTP et chemin. */
  public static final List<EndpointEntry> REST_ENDPOINTS =
      List.of(
          // --- account ---
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/admin/identities/{id}/suspension",
              "USER_SUSPEND",
              "account"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/admin/identities/{id}/reactivation",
              "USER_ENABLE",
              "account"),
          protectedEntry(
              HttpMethod.POST, "/api/v1/admin/identities/{id}/disable", "USER_DISABLE", "account"),
          protectedEntry(
              HttpMethod.DELETE, "/api/v1/admin/identities/{id}", "USER_DELETE", "account"),
          protectedEntry(HttpMethod.POST, "/api/v1/identities", "USER_CREATE", "account"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/identities/{id}/email-verification/confirmation",
              "USER_ENABLE",
              "account"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/identities/{id}/activation/resend",
              "USER_ENABLE",
              "account"),
          selfServiceEntry(HttpMethod.PATCH, "/api/v1/identities/me/email", "account"),
          selfServiceEntry(HttpMethod.POST, "/api/v1/identities/me/email/confirmation", "account"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/admin/account-operations",
              "ACCOUNT_OPERATION_READ",
              "account"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/admin/account-operations/{id}/retry",
              "ACCOUNT_OPERATION_RETRY",
              "account"),
          new EndpointEntry(
              HttpMethod.POST,
              "/api/v1/internal/permissions",
              EndpointSecurityClassification.INTERNAL_SERVICE,
              "CLIENT_ALLOWLIST(aspen.security.internal.allowed-client-ids)",
              "account"),
          new EndpointEntry(
              HttpMethod.POST,
              "/api/v1/internal/session-events",
              EndpointSecurityClassification.INTERNAL_SERVICE,
              "CLIENT_ALLOWLIST(aspen.security.internal.allowed-client-ids)",
              "session"),
          protectedEntry(
              HttpMethod.GET, "/api/v1/admin/inbox-events", "INBOX_EVENT_READ", "session"),
          protectedEntry(
              HttpMethod.GET, "/api/v1/admin/inbox-events/{id}", "INBOX_EVENT_READ", "session"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/admin/inbox-events/{id}/retry",
              "INBOX_EVENT_RETRY",
              "session"),

          // --- identity (réconciliation LOT-ID-11) ---
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/admin/reconciliation/runs",
              "RECONCILIATION_RUN",
              "identity"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/admin/reconciliation/runs",
              "RECONCILIATION_READ",
              "identity"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/admin/reconciliation/runs/{id}",
              "RECONCILIATION_READ",
              "identity"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/admin/reconciliation/divergences",
              "RECONCILIATION_READ",
              "identity"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/admin/reconciliation/divergences/{id}",
              "RECONCILIATION_READ",
              "identity"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/admin/reconciliation/divergences/{id}/resolve",
              "RECONCILIATION_RESOLVE",
              "identity"),

          // --- directory ---
          protectedEntry(
              HttpMethod.GET, "/api/v1/directory/users", "DIRECTORY_SEARCH", "directory"),
          protectedEntry(
              HttpMethod.GET, "/api/v1/directory/users/{userId}", "DIRECTORY_READ", "directory"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/directory/users/{userId}/professional-profile",
              "DIRECTORY_READ",
              "directory"),

          // --- identity ---
          selfServiceEntry(HttpMethod.GET, "/api/v1/identities/me/contacts", "identity"),
          selfServiceEntry(HttpMethod.POST, "/api/v1/identities/me/contacts", "identity"),
          selfServiceEntry(
              HttpMethod.DELETE, "/api/v1/identities/me/contacts/{contactId}", "identity"),
          selfServiceEntry(HttpMethod.GET, "/api/v1/identities/me", "identity"),
          selfServiceEntry(HttpMethod.PATCH, "/api/v1/identities/me", "identity"),
          protectedEntry(HttpMethod.GET, "/api/v1/identities/{id}", "USER_READ", "identity"),
          protectedEntry(HttpMethod.GET, "/api/v1/admin/identities", "USER_LIST", "identity"),

          // --- preferences ---
          protectedEntry(
              HttpMethod.GET, "/api/v1/preferences/me", "PREFERENCES_READ_OWN", "preferences"),
          protectedEntry(
              HttpMethod.PATCH, "/api/v1/preferences/me", "PREFERENCES_WRITE_OWN", "preferences"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/preferences/me/visibility",
              "PREFERENCES_READ_OWN",
              "preferences"),
          protectedEntry(
              HttpMethod.PUT,
              "/api/v1/preferences/me/visibility",
              "PREFERENCES_WRITE_OWN",
              "preferences"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/preferences/me/visibility/{fieldKey}",
              "PREFERENCES_WRITE_OWN",
              "preferences"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/preferences/users/{userId}",
              "PREFERENCES_READ_USER",
              "preferences"),

          // --- professional ---
          protectedEntry(
              HttpMethod.GET, "/api/v1/professional/me", "PROFESSIONAL_READ_OWN", "professional"),
          protectedEntry(
              HttpMethod.PUT, "/api/v1/professional/me", "PROFESSIONAL_WRITE_OWN", "professional"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/professional/me",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/catalog/skills",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/skills",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/professional/me/skills",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/professional/me/skills/{skillId}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/professional/me/skills/{skillId}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/experiences",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/professional/me/experiences",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/professional/me/experiences/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/professional/me/experiences/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/certifications",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/professional/me/certifications",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/professional/me/certifications/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/professional/me/certifications/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/professional/users/{userId}/certifications/{certificationId}/verification",
              "CERTIFICATION_VERIFY",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/educations",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/professional/me/educations",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/professional/me/educations/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/professional/me/educations/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/catalog/languages",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/languages",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/professional/me/languages",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/professional/me/languages/{languageId}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/professional/me/languages/{languageId}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/availability",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.PUT,
              "/api/v1/professional/me/availability",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/availability/history",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/professional/me/links",
              "PROFESSIONAL_READ_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/professional/me/links",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.PATCH,
              "/api/v1/professional/me/links/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/professional/me/links/{id}",
              "PROFESSIONAL_WRITE_OWN",
              "professional"),

          // --- session ---
          // Sonde de vivacité self-service (appelée par les autres services ASPEN avec le JWT
          // utilisateur) : pas de décision Security — ne révèle que l'état de SA propre session.
          selfServiceEntry(HttpMethod.GET, "/api/v1/sessions/me/liveness", "session"),
          protectedEntry(HttpMethod.GET, "/api/v1/sessions/me", "SESSION_READ_OWN", "session"),
          protectedEntry(
              HttpMethod.GET, "/api/v1/sessions/me/current", "SESSION_READ_OWN", "session"),
          protectedEntry(
              HttpMethod.GET, "/api/v1/sessions/me/history", "SESSION_HISTORY_READ_OWN", "session"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/sessions/me/{sessionId}",
              "SESSION_REVOKE_OWN",
              "session"),
          protectedEntry(
              HttpMethod.DELETE, "/api/v1/sessions/me/others", "SESSION_REVOKE_OWN", "session"),
          protectedEntry(
              HttpMethod.GET, "/api/v1/sessions/users/{userId}", "SESSION_READ_USER", "session"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/sessions/users/{userId}/history",
              "SESSION_HISTORY_READ_USER",
              "session"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/sessions/users/{userId}/{sessionId}",
              "SESSION_REVOKE_USER",
              "session"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/sessions/users/{userId}",
              "SESSION_REVOKE_ALL_USER",
              "session"),

          // --- storage ---
          protectedEntry(
              HttpMethod.POST, "/api/v1/profile-files/uploads", "STORAGE_WRITE_OWN", "storage"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/profile-files/{fileId}/complete",
              "STORAGE_WRITE_OWN",
              "storage"),
          protectedEntry(HttpMethod.GET, "/api/v1/profile-files/me", "STORAGE_READ_OWN", "storage"),
          protectedEntry(
              HttpMethod.GET, "/api/v1/profile-files/{fileId}", "STORAGE_READ_OWN", "storage"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/profile-files/{fileId}/download",
              "STORAGE_READ_OWN",
              "storage"),
          protectedEntry(
              HttpMethod.DELETE, "/api/v1/profile-files/{fileId}", "STORAGE_DELETE_OWN", "storage"),
          protectedEntry(
              HttpMethod.POST,
              "/api/v1/profile-files/{fileId}/certifications/{certificationId}",
              "STORAGE_WRITE_OWN",
              "storage"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/profile-files/users/{userId}",
              "STORAGE_READ_USER",
              "storage"),
          protectedEntry(
              HttpMethod.GET,
              "/api/v1/profile-files/users/{userId}/{fileId}/download",
              "STORAGE_READ_USER",
              "storage"),
          protectedEntry(
              HttpMethod.DELETE,
              "/api/v1/profile-files/users/{userId}/{fileId}",
              "STORAGE_DELETE_USER",
              "storage"));

  /** Catalogue des routes d'infrastructure et documentation. */
  public static final List<EndpointEntry> INFRASTRUCTURE_ENDPOINTS =
      List.of(
          new EndpointEntry(
              HttpMethod.GET,
              "/actuator/health",
              EndpointSecurityClassification.PUBLIC,
              "PERMIT_ALL(show-details=never)",
              "configs"),
          new EndpointEntry(
              HttpMethod.GET,
              "/actuator/health/**",
              EndpointSecurityClassification.PUBLIC,
              "PERMIT_ALL(probes)",
              "configs"),
          new EndpointEntry(
              HttpMethod.GET,
              "/actuator/info",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              "JWT_AUTHENTICATED(env=false)",
              "configs"),
          new EndpointEntry(
              HttpMethod.GET,
              "/actuator/metrics",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              "JWT_AUTHENTICATED",
              "configs"),
          new EndpointEntry(
              HttpMethod.GET,
              "/actuator/metrics/**",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              "JWT_AUTHENTICATED",
              "configs"),
          new EndpointEntry(
              HttpMethod.GET,
              "/actuator/prometheus",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              "JWT_AUTHENTICATED",
              "configs"),
          new EndpointEntry(
              HttpMethod.GET,
              "/api-docs/**",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              "PUBLIC_ONLY_IF_SWAGGER_PUBLIC_ELSE_JWT",
              "configs"),
          new EndpointEntry(
              HttpMethod.GET,
              "/swagger-ui/**",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              "PUBLIC_ONLY_IF_SWAGGER_PUBLIC_ELSE_JWT",
              "configs"));

  public static Optional<EndpointEntry> findRestEndpoint(HttpMethod method, String pathPattern) {
    return REST_ENDPOINTS.stream()
        .filter(e -> e.method().equals(method) && e.pathPattern().equals(pathPattern))
        .findFirst();
  }

  private static EndpointEntry protectedEntry(
      HttpMethod method, String pathPattern, String permissionCode, String ownerModule) {
    return new EndpointEntry(
        method,
        pathPattern,
        EndpointSecurityClassification.PROTECTED_PERMISSION,
        permissionCode,
        ownerModule);
  }

  private static EndpointEntry selfServiceEntry(
      HttpMethod method, String pathPattern, String ownerModule) {
    return new EndpointEntry(
        method,
        pathPattern,
        EndpointSecurityClassification.SELF_SERVICE_EXEMPTED,
        "SELF_SERVICE_EXEMPTED",
        ownerModule);
  }
}
