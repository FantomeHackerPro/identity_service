package fr.ece.identity_service.configs.security;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Validateur du claim {@code aud} d'un jeton JWT Keycloak lorsque l'audience attendue est
 * configurée.
 */
public class AudienceJwtValidator implements OAuth2TokenValidator<Jwt> {

  private static final OAuth2Error INVALID_AUDIENCE_ERROR =
      new OAuth2Error("invalid_token", "The required audience is missing", null);

  private final String expectedAudience;

  public AudienceJwtValidator(String expectedAudience) {
    this.expectedAudience = expectedAudience != null ? expectedAudience.trim() : "";
  }

  @Override
  public OAuth2TokenValidatorResult validate(Jwt jwt) {
    if (expectedAudience.isEmpty()) {
      return OAuth2TokenValidatorResult.success();
    }
    List<String> audiences = jwt.getAudience();
    if (audiences != null && audiences.contains(expectedAudience)) {
      return OAuth2TokenValidatorResult.success();
    }
    return OAuth2TokenValidatorResult.failure(INVALID_AUDIENCE_ERROR);
  }
}
