package fr.ece.identity_service.integration.security.services.providers;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.security.oauth2.jwt.Jwt;

class DecisionContextFactoryProviderTest {

  private static final Instant NOW = Instant.parse("2026-02-01T12:00:00Z");
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
  private final DecisionContextFactoryProvider provider = new DecisionContextFactoryProvider(clock);

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  @Test
  void shouldReturnNullWhenNoVerifiableHintIsAvailable() {
    assertThat(provider.buildContext(null)).isNull();
  }

  @Test
  void shouldReturnNullWhenJwtHasNoTimestampAndNoCorrelation() {
    Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256").subject("actor-1").build();

    assertThat(provider.buildContext(jwt)).isNull();
  }

  @Test
  void shouldDeriveFreshnessFromIssuedAtAndCurrentClock() {
    Instant issuedAt = NOW.minusSeconds(120);
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject("actor-1")
            .issuedAt(issuedAt)
            .build();

    Map<String, String> context = provider.buildContext(jwt);

    assertThat(context).containsEntry("tokenIssuedAt", issuedAt.toString());
    assertThat(context).containsEntry("tokenAgeSeconds", "120");
  }

  @Test
  void shouldDeriveAuthTimeFromInstantClaim() {
    Instant authTime = NOW.minusSeconds(300);
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject("actor-1")
            .claim("auth_time", authTime)
            .build();

    Map<String, String> context = provider.buildContext(jwt);

    assertThat(context).containsEntry("authTime", authTime.toString());
  }

  @Test
  void shouldDeriveAuthTimeFromEpochSecondsClaim() {
    long epochSeconds = NOW.minusSeconds(60).getEpochSecond();
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject("actor-1")
            .claim("auth_time", epochSeconds)
            .build();

    Map<String, String> context = provider.buildContext(jwt);

    assertThat(context).containsEntry("authTime", Instant.ofEpochSecond(epochSeconds).toString());
  }

  @Test
  void shouldNeverReportNegativeTokenAge() {
    Instant issuedAt = NOW.plusSeconds(30);
    Jwt jwt =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject("actor-1")
            .issuedAt(issuedAt)
            .build();

    Map<String, String> context = provider.buildContext(jwt);

    assertThat(context).containsEntry("tokenAgeSeconds", "0");
  }

  @Test
  void shouldIncludeCurrentCorrelationIdFromMdc() {
    MDC.put(CorrelationIdFilter.MDC_TRACE_ID_KEY, "trace-xyz");

    Map<String, String> context = provider.buildContext(null);

    assertThat(context).containsEntry("correlationId", "trace-xyz");
  }

  @Test
  void shouldIgnoreBlankCorrelationId() {
    MDC.put(CorrelationIdFilter.MDC_TRACE_ID_KEY, "   ");

    assertThat(provider.buildContext(null)).isNull();
  }

  @Test
  void shouldExposeImmutableContext() {
    MDC.put(CorrelationIdFilter.MDC_TRACE_ID_KEY, "trace-immutable");

    Map<String, String> context = provider.buildContext(null);

    assertThat(context).isNotNull();
    try {
      context.put("rogue", "value");
    } catch (UnsupportedOperationException expected) {
      // attendu : contexte immuable
    }
    assertThat(context).doesNotContainKey("rogue");
  }
}
