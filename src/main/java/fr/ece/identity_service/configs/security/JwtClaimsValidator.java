package fr.ece.identity_service.configs.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Validateur des claims obligatoires d'un access token Keycloak : {@code sub} non vide ({@code
 * ASP-ID-INC-03-002}) et distinction access token / ID token via le claim {@code typ} ({@code
 * ASP-ID-INC-03-004}). Un ID token (claim {@code typ = "ID"}) présenté comme jeton porteur est
 * rejeté.
 */
public class JwtClaimsValidator implements OAuth2TokenValidator<Jwt> {

  private static final String ACCESS_TOKEN_TYPE = "Bearer";

  private static final OAuth2Error MISSING_SUBJECT =
      new OAuth2Error("invalid_token", "The token subject is missing", null);
  private static final OAuth2Error INVALID_TOKEN_TYPE =
      new OAuth2Error("invalid_token", "The token type is not an access token", null);

  @Override
  public OAuth2TokenValidatorResult validate(Jwt jwt) {
    String subject = jwt.getSubject();
    if (subject == null || subject.isBlank()) {
      return OAuth2TokenValidatorResult.failure(MISSING_SUBJECT);
    }
    Object type = jwt.getClaim("typ");
    if (type != null && !ACCESS_TOKEN_TYPE.equalsIgnoreCase(String.valueOf(type).trim())) {
      return OAuth2TokenValidatorResult.failure(INVALID_TOKEN_TYPE);
    }
    return OAuth2TokenValidatorResult.success();
  }
}
