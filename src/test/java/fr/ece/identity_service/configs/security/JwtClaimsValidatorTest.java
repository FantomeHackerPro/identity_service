package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class JwtClaimsValidatorTest {

  @Test
  void shouldSucceedForAccessTokenWithSubject() {
    JwtClaimsValidator validator = new JwtClaimsValidator();

    assertThat(validator.validate(jwt("user-1", "Bearer")).hasErrors()).isFalse();
    assertThat(validator.validate(jwt("user-1", null)).hasErrors()).isFalse();
  }

  @Test
  void shouldFailWhenSubjectIsMissing() {
    JwtClaimsValidator validator = new JwtClaimsValidator();

    assertThat(validator.validate(jwt(null, null)).hasErrors()).isTrue();
    assertThat(validator.validate(jwt(" ", null)).hasErrors()).isTrue();
  }

  @Test
  void shouldRejectIdTokenPresentedAsAccessToken() {
    JwtClaimsValidator validator = new JwtClaimsValidator();

    assertThat(validator.validate(jwt("user-1", "ID")).hasErrors()).isTrue();
  }

  private Jwt jwt(String subject, String type) {
    Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "RS256").claim("iss", "issuer");
    if (subject != null) {
      builder.subject(subject);
    }
    if (type != null) {
      builder.claim("typ", type);
    }
    return builder.build();
  }
}
