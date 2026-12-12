package fr.ece.identity_service.integration.security.services.providers;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class SubClaimActorIdResolverTest {

  private final SubClaimActorIdResolver resolver = new SubClaimActorIdResolver();

  @Test
  void shouldReturnTrimmedSubjectClaim() {
    Jwt jwt =
        Jwt.withTokenValue("token").header("alg", "RS256").subject(" keycloak-sub-1 ").build();

    assertThat(resolver.resolve(jwt)).isEqualTo("keycloak-sub-1");
  }

  @Test
  void shouldReturnNullWhenSubjectIsBlankMissingOrTokenAbsent() {
    Jwt blankSubject = Jwt.withTokenValue("token").header("alg", "RS256").subject("   ").build();
    Jwt missingSubject =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .claim("iss", "https://keycloak/realms/aspen")
            .build();

    assertThat(resolver.resolve(blankSubject)).isNull();
    assertThat(resolver.resolve(missingSubject)).isNull();
    assertThat(resolver.resolve(null)).isNull();
  }
}
