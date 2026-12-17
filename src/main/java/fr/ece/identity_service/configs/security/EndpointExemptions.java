package fr.ece.identity_service.configs.security;

import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpMethod;

/**
 * Registre individuel des exemptions à l'évaluation centralisée Security Service ({@code
 * ASP-ID-INC-05-005}, {@code RG-ID-INC-05-004/006/007}, {@code CA-ID-INC-05-005/006}).
 *
 * <p>Chaque endpoint non {@link EndpointSecurityClassification#PROTECTED_PERMISSION} fait l'objet
 * d'une entrée explicite justifiant l'exemption et les contrôles locaux qui s'appliquent en
 * remplacement de l'évaluation centralisée. Aucune exemption de préfixe générique non maîtrisé
 * n'est accordée aux endpoints métier : les motifs auto-service et internes sont des chemins exacts
 * ; seuls les endpoints d'infrastructure/documentation utilisent des préfixes gérés ({@code
 * /actuator/**}, {@code /api-docs/**}, {@code /swagger-ui/**}).
 *
 * <p>La cohérence registre ↔ {@link EndpointSecurityCatalog} est vérifiée par {@code
 * EndpointClassificationGateTest} : toute route ajoutée sans exemption enregistrée ou toute
 * exemption orpheline fait échouer le build.
 */
public final class EndpointExemptions {

  private EndpointExemptions() {}

  /**
   * Exemption individuelle : endpoint, classification, justification métier et contrôles locaux
   * garantissant la sécurité en l'absence d'évaluation centralisée.
   */
  public record ExemptionEntry(
      HttpMethod method,
      String pathPattern,
      EndpointSecurityClassification classification,
      String justification,
      String localControls) {}

  private static final String SELF_SERVICE_JUSTIFICATION =
      "Opération sur le compte de l'utilisateur authentifié lui-même ; Identity reste"
          + " propriétaire du statut du compte et aucune décision métier externe n'est requise.";
  private static final String SELF_SERVICE_CONTROLS =
      "JWT Bearer valide obligatoire, statut ACTIVE contrôlé par ActiveAccountFilter (hors /me)"
          + " ou au niveau service (/me), ressource strictement limitée au sujet du jeton (sub),"
          + " aucun @PreAuthorize.";
  private static final String INTERNAL_JUSTIFICATION =
      "Républication des codes de permission vers Keycloak par un client de service autorisé ;"
          + " appel service-à-service sans acteur utilisateur à évaluer.";
  private static final String INTERNAL_CONTROLS =
      "JWT technique Keycloak valide + allowlist client_id/azp"
          + " (aspen.security.internal.allowed-client-ids) + scopes requis"
          + " (aspen.security.internal.required-scopes) + aucune évaluation SecurityService"
          + " (anti-boucle ASP-ID-INC-05-006).";
  private static final String HEALTH_JUSTIFICATION =
      "Sonde de disponibilité (liveness/readiness) sans authentification.";
  private static final String HEALTH_CONTROLS =
      "show-details=never, exposition Actuator limitée à health,info,metrics,prometheus,"
          + " aucune donnée sensible.";
  private static final String INFRA_JUSTIFICATION =
      "Endpoint d'observabilité ou de documentation sans donnée métier sensible.";
  private static final String JWT_INFRA_CONTROLS =
      "JWT authentifié obligatoire ; métriques à faible cardinalité, info.env désactivé,"
          + " aucune route métier exposée.";
  private static final String DOCS_JUSTIFICATION =
      "Documentation OpenAPI ; publique uniquement lorsque aspen.security.swagger-public=true"
          + " (profil local), JWT requis sinon.";
  private static final String DOCS_CONTROLS =
      "swagger-public=false par défaut → JWT authentifié ; aucune route sensible exposée.";

  /** Registre exhaustif des exemptions, une entrée par endpoint et méthode HTTP. */
  public static final List<ExemptionEntry> EXEMPTIONS =
      List.of(
          // --- self-service (compte de l'utilisateur authentifié) ---
          selfService(HttpMethod.GET, "/api/v1/identities/me"),
          selfService(HttpMethod.PATCH, "/api/v1/identities/me"),
          selfService(HttpMethod.GET, "/api/v1/identities/me/contacts"),
          selfService(HttpMethod.POST, "/api/v1/identities/me/contacts"),
          selfService(HttpMethod.DELETE, "/api/v1/identities/me/contacts/{contactId}"),
          selfService(HttpMethod.PATCH, "/api/v1/identities/me/email"),
          selfService(HttpMethod.POST, "/api/v1/identities/me/email/confirmation"),
          selfService(HttpMethod.GET, "/api/v1/sessions/me/liveness"),

          // --- interne service-à-service ---
          new ExemptionEntry(
              HttpMethod.POST,
              "/api/v1/internal/permissions",
              EndpointSecurityClassification.INTERNAL_SERVICE,
              INTERNAL_JUSTIFICATION,
              INTERNAL_CONTROLS),
          new ExemptionEntry(
              HttpMethod.POST,
              "/api/v1/internal/session-events",
              EndpointSecurityClassification.INTERNAL_SERVICE,
              "Réception d'événements Keycloak poussés par l'Event Listener SPI ;"
                  + " appel service-à-service sans acteur utilisateur à évaluer.",
              INTERNAL_CONTROLS),
          new ExemptionEntry(
              HttpMethod.GET,
              "/api/v1/internal/subjects/{subject}/status",
              EndpointSecurityClassification.INTERNAL_SERVICE,
              "Lecture du statut applicatif d'un sujet par le Security Service"
                  + " (vérification de compte pour les décisions sensibles) ;"
                  + " appel service-à-service sans acteur utilisateur à évaluer.",
              INTERNAL_CONTROLS),

          // --- sondes de disponibilité publiques ---
          new ExemptionEntry(
              HttpMethod.GET,
              "/actuator/health",
              EndpointSecurityClassification.PUBLIC,
              HEALTH_JUSTIFICATION,
              HEALTH_CONTROLS),
          new ExemptionEntry(
              HttpMethod.GET,
              "/actuator/health/**",
              EndpointSecurityClassification.PUBLIC,
              HEALTH_JUSTIFICATION,
              HEALTH_CONTROLS),

          // --- observabilité authentifiée ---
          infra(HttpMethod.GET, "/actuator/info"),
          infra(HttpMethod.GET, "/actuator/metrics"),
          infra(HttpMethod.GET, "/actuator/metrics/**"),
          infra(HttpMethod.GET, "/actuator/prometheus"),

          // --- documentation OpenAPI ---
          new ExemptionEntry(
              HttpMethod.GET,
              "/api-docs/**",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              DOCS_JUSTIFICATION,
              DOCS_CONTROLS),
          new ExemptionEntry(
              HttpMethod.GET,
              "/swagger-ui/**",
              EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
              DOCS_JUSTIFICATION,
              DOCS_CONTROLS));

  private static ExemptionEntry selfService(HttpMethod method, String pathPattern) {
    return new ExemptionEntry(
        method,
        pathPattern,
        EndpointSecurityClassification.SELF_SERVICE_EXEMPTED,
        SELF_SERVICE_JUSTIFICATION,
        SELF_SERVICE_CONTROLS);
  }

  private static ExemptionEntry infra(HttpMethod method, String pathPattern) {
    return new ExemptionEntry(
        method,
        pathPattern,
        EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED,
        INFRA_JUSTIFICATION,
        JWT_INFRA_CONTROLS);
  }

  /** Retrouve l'exemption enregistrée pour une méthode et un motif de chemin donnés. */
  public static Optional<ExemptionEntry> find(HttpMethod method, String pathPattern) {
    return EXEMPTIONS.stream()
        .filter(e -> e.method().equals(method) && e.pathPattern().equals(pathPattern))
        .findFirst();
  }
}
