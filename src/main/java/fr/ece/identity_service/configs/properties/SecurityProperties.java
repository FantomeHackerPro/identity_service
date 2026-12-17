package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés de sécurité externalisées du microservice ASPEN Identity Service.
 *
 * @param swaggerPublic autorise l'accès public à OpenAPI/Swagger (local uniquement)
 * @param jwt paramètres de validation des jetons JWT Keycloak
 * @param cors paramètres CORS par liste explicite d'origines
 * @param internal clients de service autorisés sur les endpoints internes
 */
@ConfigurationProperties(prefix = "aspen.security")
public record SecurityProperties(
    boolean swaggerPublic, JwtProperties jwt, CorsProperties cors, InternalProperties internal) {

  public SecurityProperties {
    jwt = jwt != null ? jwt : new JwtProperties(null, null, null, null);
    cors = cors != null ? cors : new CorsProperties(List.of());
    internal = internal != null ? internal : new InternalProperties(List.of(), List.of());
  }

  /**
   * @param audience audience JWT attendue (claim {@code aud}) — obligatoire dans tous les profils
   *     ({@code ASP-ID-INC-03-001})
   * @param jwksConnectTimeout timeout de connexion des appels JWKS
   * @param jwksReadTimeout timeout de lecture des appels JWKS
   * @param blockedKeyIds identifiants de clés Keycloak ({@code kid}) explicitement bloqués (clés
   *     compromises) — liste vide = aucune clé bloquée ({@code ASP-ID-INC-03-009})
   */
  public record JwtProperties(
      String audience,
      Duration jwksConnectTimeout,
      Duration jwksReadTimeout,
      List<String> blockedKeyIds) {

    public JwtProperties {
      audience = audience != null ? audience.trim() : "";
      jwksConnectTimeout = jwksConnectTimeout != null ? jwksConnectTimeout : Duration.ofSeconds(2);
      jwksReadTimeout = jwksReadTimeout != null ? jwksReadTimeout : Duration.ofSeconds(5);
      blockedKeyIds =
          blockedKeyIds != null
              ? blockedKeyIds.stream()
                  .filter(id -> id != null && !id.isBlank())
                  .map(String::trim)
                  .toList()
              : List.of();
    }
  }

  public record CorsProperties(List<String> allowedOrigins) {
    public CorsProperties {
      allowedOrigins = allowedOrigins != null ? List.copyOf(allowedOrigins) : List.of();
    }
  }

  /**
   * @param allowedClientIds identifiants clients Keycloak (claim {@code azp}/{@code client_id})
   *     autorisés à appeler les endpoints {@code /api/v1/internal/**} — liste vide = tout refusé
   * @param requiredScopes scopes techniques exigés sur les endpoints internes (granularité
   *     interservices, {@code ASP-ID-INC-06-004}) — liste vide = aucun scope supplémentaire requis
   */
  public record InternalProperties(List<String> allowedClientIds, List<String> requiredScopes) {
    public InternalProperties {
      allowedClientIds =
          allowedClientIds != null
              ? allowedClientIds.stream()
                  .filter(id -> id != null && !id.isBlank())
                  .map(String::trim)
                  .toList()
              : List.of();
      requiredScopes =
          requiredScopes != null
              ? requiredScopes.stream()
                  .filter(scope -> scope != null && !scope.isBlank())
                  .map(String::trim)
                  .toList()
              : List.of();
    }
  }
}
