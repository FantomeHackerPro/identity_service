package fr.ece.identity_service.configs.properties;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés de sécurité externalisées du microservice ASPEN Identity Service.
 *
 * @param swaggerPublic autorise l'accès public à OpenAPI/Swagger (local uniquement)
 * @param jwt paramètres de validation des jetons JWT Keycloak
 * @param cors paramètres CORS par liste explicite d'origines
 */
@ConfigurationProperties(prefix = "aspen.security")
public record SecurityProperties(boolean swaggerPublic, JwtProperties jwt, CorsProperties cors) {

  public SecurityProperties {
    jwt = jwt != null ? jwt : new JwtProperties("");
    cors = cors != null ? cors : new CorsProperties(List.of());
  }

  public record JwtProperties(String audience) {}

  public record CorsProperties(List<String> allowedOrigins) {
    public CorsProperties {
      allowedOrigins = allowedOrigins != null ? List.copyOf(allowedOrigins) : List.of();
    }
  }
}
