package fr.ece.identity_service.session.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenSessionProperties;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.session.services.SessionLivenessService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

/**
 * Implémentation de {@link SessionLivenessService} sur la projection locale {@code user_session}.
 *
 * <p>Aucun appel réseau : lecture repository uniquement. Une session connue non {@code ACTIVE} est
 * refusée immédiatement ; une session pas encore projetée (polling Keycloak ~1 min) est tolérée
 * pendant {@code aspen.session.liveness-grace} (défaut {@code PT90S}) à compter de {@code iat} du
 * jeton, puis refusée — borne résiduelle ~90 s vs 300 s ({@code exp}).
 */
@Service
public class SessionLivenessServiceProvider implements SessionLivenessService {

  private final UserSessionRepository userSessionRepository;
  private final AspenSessionProperties sessionProperties;
  private final Clock clock;

  public SessionLivenessServiceProvider(
      UserSessionRepository userSessionRepository,
      AspenSessionProperties sessionProperties,
      Clock clock) {
    this.userSessionRepository = userSessionRepository;
    this.sessionProperties = sessionProperties;
    this.clock = clock;
  }

  @Override
  public void assertSessionActive(Jwt jwt) {
    if (!isSessionActive(jwt)) {
      throw new ApiException(
          ErrorCode.AUTHENTICATION_REQUIRED, "Session is not active or not yet synchronized");
    }
  }

  @Override
  public boolean isSessionActive(Jwt jwt) {
    if (jwt == null) {
      return false;
    }
    String sid = jwt.getClaimAsString("sid");
    if (sid != null && !sid.isBlank()) {
      Optional<UserSession> session = userSessionRepository.findByKeycloakSessionId(sid.strip());
      if (session.isPresent()) {
        return session.get().getStatus() == SessionStatus.ACTIVE;
      }
    }
    Instant issuedAt = jwt.getIssuedAt();
    Duration grace = sessionProperties.livenessGrace();
    return issuedAt != null && Duration.between(issuedAt, Instant.now(clock)).compareTo(grace) <= 0;
  }
}
