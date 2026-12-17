package fr.ece.identity_service.session.services.providers;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.properties.AspenSessionProperties;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.oauth2.jwt.Jwt;

class SessionLivenessServiceProviderTest {

  private static final Instant NOW = Instant.parse("2026-12-16T21:00:00Z");
  private static final Duration GRACE = Duration.ofSeconds(90);

  private UserSessionRepository userSessionRepository;
  private SessionLivenessServiceProvider provider;

  @BeforeEach
  void setUp() {
    userSessionRepository = mock(UserSessionRepository.class);
    provider =
        new SessionLivenessServiceProvider(
            userSessionRepository,
            new AspenSessionProperties(
                Duration.ofDays(90),
                Duration.ofMinutes(60),
                Duration.ofMinutes(1),
                false,
                true,
                1,
                10,
                Duration.ofSeconds(30),
                100,
                Duration.ofMinutes(1),
                Duration.ofHours(1),
                20,
                GRACE),
            Clock.fixed(NOW, ZoneOffset.UTC));
  }

  private Jwt jwtWith(String sid, Instant iat) {
    Jwt.Builder builder =
        Jwt.withTokenValue("token").header("alg", "RS256").subject("sub-1").issuedAt(iat);
    if (sid != null) {
      builder.claim("sid", sid);
    }
    return builder.build();
  }

  private UserSession sessionWithStatus(SessionStatus status) {
    return UserSession.builder().id(UUID.randomUUID()).status(status).build();
  }

  @Test
  void shouldAcceptWhenSessionIsActive() {
    String sid = "sess-1";
    when(userSessionRepository.findByKeycloakSessionId(sid))
        .thenReturn(Optional.of(sessionWithStatus(SessionStatus.ACTIVE)));

    assertThatCode(() -> provider.assertSessionActive(jwtWith(sid, NOW.minusSeconds(600))))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldRejectWhenSessionIsRevoked() {
    String sid = "sess-1";
    when(userSessionRepository.findByKeycloakSessionId(sid))
        .thenReturn(Optional.of(sessionWithStatus(SessionStatus.REVOKED)));

    assertThatThrownBy(() -> provider.assertSessionActive(jwtWith(sid, NOW.minusSeconds(10))))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("not active");
  }

  @Test
  void shouldRejectWhenSessionIsTerminated() {
    String sid = "sess-1";
    when(userSessionRepository.findByKeycloakSessionId(sid))
        .thenReturn(Optional.of(sessionWithStatus(SessionStatus.TERMINATED)));

    assertThatThrownBy(() -> provider.assertSessionActive(jwtWith(sid, NOW.minusSeconds(10))))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void shouldAcceptAbsentSessionWithinPollingGrace() {
    when(userSessionRepository.findByKeycloakSessionId(Mockito.anyString()))
        .thenReturn(Optional.empty());

    // iat il y a 30 s < grâce 90 s : session pas encore projetée par le polling
    assertThatCode(() -> provider.assertSessionActive(jwtWith("sess-new", NOW.minusSeconds(30))))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldRejectAbsentSessionBeyondPollingGrace() {
    when(userSessionRepository.findByKeycloakSessionId(Mockito.anyString()))
        .thenReturn(Optional.empty());

    // iat il y a 120 s > grâce 90 s : session introuvable = suspect, refus
    assertThatThrownBy(
            () -> provider.assertSessionActive(jwtWith("sess-ghost", NOW.minusSeconds(120))))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("not yet synchronized");
  }

  @Test
  void shouldRejectWhenIssuedAtIsMissingAndSessionAbsent() {
    when(userSessionRepository.findByKeycloakSessionId(Mockito.anyString()))
        .thenReturn(Optional.empty());

    Jwt jwtNoIat =
        Jwt.withTokenValue("token")
            .header("alg", "RS256")
            .subject("sub-1")
            .claim("sid", "sess-x")
            .build();

    assertThatThrownBy(() -> provider.assertSessionActive(jwtNoIat))
        .isInstanceOf(ApiException.class);
  }

  @Test
  void shouldRejectNullJwt() {
    assertThatThrownBy(() -> provider.assertSessionActive(null)).isInstanceOf(ApiException.class);
  }

  @Test
  void shouldApplyGraceWhenSidClaimIsAbsent() {
    when(userSessionRepository.findByKeycloakSessionId(Mockito.anyString()))
        .thenReturn(Optional.empty());

    // pas de sid : même règle de grâce sur iat
    assertThatCode(() -> provider.assertSessionActive(jwtWith(null, NOW.minusSeconds(10))))
        .doesNotThrowAnyException();
    assertThatThrownBy(() -> provider.assertSessionActive(jwtWith(null, NOW.minusSeconds(300))))
        .isInstanceOf(ApiException.class);
  }
}
