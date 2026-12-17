package fr.ece.identity_service.configs.security;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Validateur de l'en-tête JWS d'un jeton Keycloak : restreint les algorithmes cryptographiques
 * autorisés (asymétriques uniquement — {@code ASP-ID-INC-03-003}), impose la présence de
 * l'identifiant de clé {@code kid} ({@code ASP-ID-INC-03-005}) et rejette les clés explicitement
 * bloquées (clés compromises — {@code ASP-ID-INC-03-009}).
 */
public class JwtHeaderValidator implements OAuth2TokenValidator<Jwt> {

  /** Algorithmes de signature asymétriques RSA autorisés (RSASSA-PKCS1-v1_5 et PSS). */
  private static final Set<String> ALLOWED_ALGORITHMS =
      Set.of("RS256", "RS384", "RS512", "PS256", "PS384", "PS512");

  private static final OAuth2Error INVALID_ALGORITHM =
      new OAuth2Error("invalid_token", "The token signing algorithm is not allowed", null);
  private static final OAuth2Error MISSING_KEY_ID =
      new OAuth2Error("invalid_token", "The token signing key id is missing", null);
  private static final OAuth2Error BLOCKED_KEY =
      new OAuth2Error("invalid_token", "The token signing key is blocked", null);

  private final Set<String> blockedKeyIds;

  public JwtHeaderValidator(List<String> blockedKeyIds) {
    this.blockedKeyIds =
        blockedKeyIds == null
            ? Set.of()
            : blockedKeyIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(id -> id.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
  }

  @Override
  public OAuth2TokenValidatorResult validate(Jwt jwt) {
    Object algorithm = jwt.getHeaders().get("alg");
    if (algorithm == null
        || !ALLOWED_ALGORITHMS.contains(String.valueOf(algorithm).toUpperCase(Locale.ROOT))) {
      return OAuth2TokenValidatorResult.failure(INVALID_ALGORITHM);
    }
    Object keyId = jwt.getHeaders().get("kid");
    if (keyId == null || String.valueOf(keyId).isBlank()) {
      return OAuth2TokenValidatorResult.failure(MISSING_KEY_ID);
    }
    if (blockedKeyIds.contains(String.valueOf(keyId).trim().toLowerCase(Locale.ROOT))) {
      return OAuth2TokenValidatorResult.failure(BLOCKED_KEY);
    }
    return OAuth2TokenValidatorResult.success();
  }
}
