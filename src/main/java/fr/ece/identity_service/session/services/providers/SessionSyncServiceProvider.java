package fr.ece.identity_service.session.services.providers;

import fr.ece.identity_service.configs.properties.AspenSessionProperties;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import fr.ece.identity_service.session.entities.SessionEvent;
import fr.ece.identity_service.session.entities.SessionEventResult;
import fr.ece.identity_service.session.entities.SessionEventSource;
import fr.ece.identity_service.session.entities.SessionEventType;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.session.services.SessionSyncService;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestrateur d'ingestion des événements Keycloak, de réconciliation périodique (60 min) et de
 * purge de rétention (`P90D`) avec verrous PostgreSQL advisory lock (`DEC-SES-01`, `DEC-SES-02`).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionSyncServiceProvider implements SessionSyncService {

  private static final long EVENT_POLL_LOCK_KEY = 700_001L;
  private static final long RECONCILE_LOCK_KEY = 700_002L;
  private static final long PURGE_LOCK_KEY = 700_003L;

  private final KeycloakAdminService keycloakAdminService;
  private final UserIdentityService userIdentityService;
  private final UserSessionRepository userSessionRepository;
  private final SessionEventRepository sessionEventRepository;
  private final SessionServiceProvider sessionServiceProvider;
  private final AspenSessionProperties sessionProperties;
  private final TransactionTemplate transactionTemplate;
  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;

  @Scheduled(fixedDelayString = "${aspen.session.event-polling-interval:PT1M}")
  public void scheduledEventPoll() {
    pollKeycloakEvents();
  }

  @Scheduled(fixedDelayString = "${aspen.session.reconciliation-interval:PT60M}")
  public void scheduledReconciliation() {
    reconcileActiveSessions();
  }

  @Scheduled(cron = "0 0 3 * * *")
  public void scheduledRetentionPurge() {
    purgeExpiredSessionData();
  }

  @Override
  public int pollKeycloakEvents() {
    return executeWithSessionAdvisoryLock(
        EVENT_POLL_LOCK_KEY,
        () -> {
          LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
          List<KeycloakUserEventRepresentation> events;
          try {
            events = keycloakAdminService.listUserEvents(today.minusDays(1), today, 0, 200);
          } catch (KeycloakOperationException ex) {
            log.warn("Keycloak event polling failed code={}", ex.getSafeCode());
            return 0;
          }

          int ingested = 0;
          for (KeycloakUserEventRepresentation event : events) {
            if (ingestSingleEvent(event)) {
              ingested++;
            }
          }
          return ingested;
        });
  }

  @Override
  public int reconcileActiveSessions() {
    return executeWithSessionAdvisoryLock(
        RECONCILE_LOCK_KEY,
        () -> {
          List<UUID> userIds =
              userSessionRepository.findDistinctUserIdentityIdsByStatusIn(
                  List.of(SessionStatus.ACTIVE, SessionStatus.UNKNOWN));
          int reconciledUsers = 0;
          for (UUID userId : userIds) {
            UserIdentityAccountView identity = userIdentityService.getAccountViewById(userId);
            if (identity.keycloakUserId() == null || identity.keycloakUserId().isBlank()) {
              continue;
            }
            try {
              List<KeycloakUserSessionRepresentation> liveSessions =
                  keycloakAdminService.listUserSessions(identity.keycloakUserId());
              sessionServiceProvider.syncLiveSessionsInShortTx(
                  userId, liveSessions, SessionEventSource.SYSTEM, null);
              recordSyncMarker(userId);
              reconciledUsers++;
            } catch (KeycloakOperationException ex) {
              log.warn(
                  "Session reconciliation failed for userId={} code={}", userId, ex.getSafeCode());
              sessionServiceProvider.markUserActiveSessionsUnknown(
                  userId, SessionEventSource.SYSTEM, null);
            }
          }
          return reconciledUsers;
        });
  }

  @Override
  public int purgeExpiredSessionData() {
    Instant cutoff = Instant.now(clock).minus(sessionProperties.historyRetention());
    Integer deleted =
        transactionTemplate.execute(
            status -> {
              Boolean acquired = userSessionRepository.tryAdvisoryXactLock(PURGE_LOCK_KEY);
              if (!Boolean.TRUE.equals(acquired)) {
                return 0;
              }
              int deletedEvents = sessionEventRepository.deleteEventsOlderThan(cutoff);
              int deletedSessions = userSessionRepository.deleteInactiveSessionsOlderThan(cutoff);
              log.info(
                  "Purged expired session data cutoff={} events={} sessions={}",
                  cutoff,
                  deletedEvents,
                  deletedSessions);
              return deletedEvents + deletedSessions;
            });
    return deleted != null ? deleted : 0;
  }

  private boolean ingestSingleEvent(KeycloakUserEventRepresentation event) {
    SessionEventType mappedType = mapEventType(event.type());
    if (mappedType == null || event.userId() == null || event.userId().isBlank()) {
      return false;
    }

    Optional<UserIdentityAccountView> identityOpt =
        userIdentityService.findAccountViewByKeycloakSubject(event.userId());
    if (identityOpt.isEmpty()) {
      return false;
    }

    UUID identityId = identityOpt.get().id();
    String externalEventId = resolveExternalEventId(event);
    if (sessionEventRepository.existsByExternalEventId(externalEventId)) {
      return false;
    }

    Instant occurredAt = event.occurredAt() != null ? event.occurredAt() : Instant.now(clock);
    SessionEventResult result =
        event.error() == null || event.error().isBlank()
            ? SessionEventResult.SUCCESS
            : SessionEventResult.FAILURE;
    InetAddress ip = SessionServiceProvider.parseInet(event.ipAddress());
    String userAgent = extractSafeUserAgent(event.details());

    try {
      Boolean saved =
          transactionTemplate.execute(
              status -> {
                if (sessionEventRepository.existsByExternalEventId(externalEventId)) {
                  return false;
                }
                Instant now = Instant.now(clock);
                UUID localSessionId =
                    upsertSessionFromEvent(
                        event, identityId, mappedType, result, occurredAt, ip, userAgent, now);

                Map<String, Object> metadata =
                    event.clientId() != null && !event.clientId().isBlank()
                        ? Map.of("clientId", event.clientId().strip())
                        : null;

                sessionEventRepository.saveAndFlush(
                    SessionEvent.builder()
                        .sessionId(localSessionId)
                        .userIdentityId(identityId)
                        .externalEventId(externalEventId)
                        .eventType(mappedType)
                        .result(result)
                        .occurredAt(occurredAt)
                        .source(SessionEventSource.KEYCLOAK)
                        .ipAddress(ip)
                        .userAgent(userAgent)
                        .metadata(metadata)
                        .build());
                return true;
              });
      return Boolean.TRUE.equals(saved);
    } catch (DataIntegrityViolationException duplicateEx) {
      return false;
    }
  }

  private UUID upsertSessionFromEvent(
      KeycloakUserEventRepresentation event,
      UUID identityId,
      SessionEventType mappedType,
      SessionEventResult result,
      Instant occurredAt,
      InetAddress ip,
      String userAgent,
      Instant now) {
    if (event.sessionId() == null || event.sessionId().isBlank()) {
      return null;
    }
    String kcSessionId = event.sessionId().strip();
    if (mappedType == SessionEventType.LOGIN && result == SessionEventResult.SUCCESS) {
      UserSession session =
          userSessionRepository
              .findByKeycloakSessionId(kcSessionId)
              .orElseGet(
                  () ->
                      UserSession.builder()
                          .keycloakSessionId(kcSessionId)
                          .userIdentityId(identityId)
                          .startedAt(occurredAt)
                          .createdAt(now)
                          .build());
      session.setStatus(SessionStatus.ACTIVE);
      session.setLastSeenAt(occurredAt);
      session.setEndedAt(null);
      if (event.clientId() != null && !event.clientId().isBlank()) {
        session.setClientId(truncate(event.clientId().strip(), 150));
      }
      if (ip != null) {
        session.setIpAddress(ip);
      }
      if (userAgent != null) {
        session.setUserAgent(userAgent);
      }
      session.setUpdatedAt(now);
      return userSessionRepository.saveAndFlush(session).getId();
    }

    if (mappedType == SessionEventType.LOGOUT) {
      Optional<UserSession> existing = userSessionRepository.findByKeycloakSessionId(kcSessionId);
      if (existing.isPresent()) {
        UserSession session = existing.get();
        session.setStatus(SessionStatus.REVOKED);
        session.setEndedAt(occurredAt);
        session.setUpdatedAt(now);
        return userSessionRepository.saveAndFlush(session).getId();
      }
    }
    return null;
  }

  private void recordSyncMarker(UUID userIdentityId) {
    transactionTemplate.executeWithoutResult(
        status ->
            sessionEventRepository.save(
                SessionEvent.builder()
                    .userIdentityId(userIdentityId)
                    .eventType(SessionEventType.SESSION_SYNCED)
                    .result(SessionEventResult.SUCCESS)
                    .occurredAt(Instant.now(clock))
                    .source(SessionEventSource.SYSTEM)
                    .build()));
  }

  private int executeWithSessionAdvisoryLock(long lockKey, Supplier<Integer> task) {
    Integer result =
        jdbcTemplate.execute(
            (ConnectionCallback<Integer>)
                connection -> {
                  boolean acquired = tryAdvisoryLock(connection, lockKey);
                  if (!acquired) {
                    return 0;
                  }
                  try {
                    return task.get();
                  } finally {
                    unlockAdvisoryLock(connection, lockKey);
                  }
                });
    return result != null ? result : 0;
  }

  private static boolean tryAdvisoryLock(java.sql.Connection connection, long lockKey)
      throws SQLException {
    try (PreparedStatement stmt = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
      stmt.setLong(1, lockKey);
      try (ResultSet rs = stmt.executeQuery()) {
        return rs.next() && rs.getBoolean(1);
      }
    }
  }

  private static void unlockAdvisoryLock(java.sql.Connection connection, long lockKey) {
    try (PreparedStatement stmt = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
      stmt.setLong(1, lockKey);
      stmt.execute();
    } catch (SQLException ex) {
      log.warn("Failed to release PostgreSQL advisory lock {}", lockKey, ex);
    }
  }

  private static SessionEventType mapEventType(String rawType) {
    if (rawType == null || rawType.isBlank()) {
      return null;
    }
    return switch (rawType.strip().toUpperCase(Locale.ROOT)) {
      case "LOGIN", "LOGIN_ERROR" -> SessionEventType.LOGIN;
      case "LOGOUT", "LOGOUT_ERROR" -> SessionEventType.LOGOUT;
      case "USER_SESSION_CREATE" -> SessionEventType.SESSION_CREATED;
      case "USER_SESSION_DELETE", "REMOVE_SESSION" -> SessionEventType.SESSION_REVOKED;
      default -> null;
    };
  }

  private static String resolveExternalEventId(KeycloakUserEventRepresentation event) {
    if (event.id() != null && !event.id().isBlank()) {
      return truncate(event.id().strip(), 200);
    }
    String canonical =
        String.join(
            "|",
            nullToEmpty(event.type()),
            nullToEmpty(event.userId()),
            nullToEmpty(event.sessionId()),
            event.time() != null ? event.time().toString() : "",
            nullToEmpty(event.clientId()),
            nullToEmpty(event.ipAddress()));
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return "hash:"
          + HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }

  private static String extractSafeUserAgent(Map<String, String> details) {
    if (details == null || details.isEmpty()) {
      return null;
    }
    String raw = details.get("user_agent");
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return truncate(raw.strip(), 500);
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value.strip();
  }

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }
}
