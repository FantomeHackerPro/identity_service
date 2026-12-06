package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

class AudienceJwtValidatorTest {

  @Test
  void shouldSucceedWhenExpectedAudienceIsPresent() {
    AudienceJwtValidator validator = new AudienceJwtValidator("aspen-identity-service");
    Jwt jwt = buildJwt(List.of("account", "aspen-identity-service"));

    OAuth2TokenValidatorResult result = validator.validate(jwt);

    assertThat(result.hasErrors()).isFalse();
  }

  @Test
  void shouldFailWhenAudienceIsWrongOrMissing() {
    AudienceJwtValidator validator = new AudienceJwtValidator("aspen-identity-service");
    Jwt wrongAudienceJwt = buildJwt(List.of("other-service"));
    Jwt missingAudienceJwt = buildJwt(null);

    assertThat(validator.validate(wrongAudienceJwt).hasErrors()).isTrue();
    assertThat(validator.validate(missingAudienceJwt).hasErrors()).isTrue();
  }

  @Test
  void shouldSucceedWhenExpectedAudienceIsBlank() {
    AudienceJwtValidator validator = new AudienceJwtValidator(" ");
    Jwt jwt = buildJwt(List.of("anything"));

    assertThat(validator.validate(jwt).hasErrors()).isFalse();
  }

  private Jwt buildJwt(List<String> audiences) {
    Jwt.Builder builder =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject("user-123")
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(300))
            .claims(claims -> claims.putAll(Map.of("sub", "user-123")));
    if (audiences != null) {
      builder.audience(audiences);
    }
    return builder.build();
  }
}
