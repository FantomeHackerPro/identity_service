package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class JwtHeaderValidatorTest {

  @Test
  void shouldSucceedForAllowedAlgorithmAndKnownKid() {
    JwtHeaderValidator validator = new JwtHeaderValidator(List.of());

    assertThat(validator.validate(jwt("RS256", "test-kid")).hasErrors()).isFalse();
    assertThat(validator.validate(jwt("PS256", "test-kid")).hasErrors()).isFalse();
  }

  @Test
  void shouldFailWhenAlgorithmIsNotAllowed() {
    JwtHeaderValidator validator = new JwtHeaderValidator(List.of());

    assertThat(validator.validate(jwt("none", "test-kid")).hasErrors()).isTrue();
    assertThat(validator.validate(jwt("HS256", "test-kid")).hasErrors()).isTrue();
    assertThat(validator.validate(jwt(null, "test-kid")).hasErrors()).isTrue();
  }

  @Test
  void shouldFailWhenKidIsMissing() {
    JwtHeaderValidator validator = new JwtHeaderValidator(List.of());

    assertThat(validator.validate(jwt("RS256", null)).hasErrors()).isTrue();
    assertThat(validator.validate(jwt("RS256", " ")).hasErrors()).isTrue();
  }

  @Test
  void shouldFailWhenKidIsBlocked() {
    JwtHeaderValidator validator = new JwtHeaderValidator(List.of("COMPROMISED-KID"));

    assertThat(validator.validate(jwt("RS256", "compromised-kid")).hasErrors()).isTrue();
    assertThat(validator.validate(jwt("RS256", "other-kid")).hasErrors()).isFalse();
  }

  private Jwt jwt(String algorithm, String kid) {
    Jwt.Builder builder = Jwt.withTokenValue("token").subject("user");
    if (algorithm != null) {
      builder.header("alg", algorithm);
    }
    if (kid != null) {
      builder.header("kid", kid);
    }
    return builder.build();
  }
}
