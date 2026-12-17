package fr.ece.identity_service.session.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenSessionProperties;
import fr.ece.identity_service.configs.security.SessionLifecycleHook;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import fr.ece.identity_service.session.dtos.response.SessionEventResponse;
import fr.ece.identity_service.session.dtos.response.SessionRevocationResponse;
import fr.ece.identity_service.session.dtos.response.UserSessionResponse;
import fr.ece.identity_service.session.entities.SessionEvent;
import fr.ece.identity_service.session.entities.SessionEventResult;
import fr.ece.identity_service.session.entities.SessionEventSource;
import fr.ece.identity_service.session.entities.SessionEventType;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.mapper.SessionEventMapper;
import fr.ece.identity_service.session.mapper.UserSessionMapper;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.session.services.SessionService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Implémentation métier du module {@code session} : Keycloak reste la source de vérité des sessions
 * actives et aucune requête réseau n'est exécutée dans une transaction SQL.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionServiceProvider implements SessionService, SessionLifecycleHook {

  private static final int DEFAULT_PAGE_SIZE = 20;
  static final int MAX_PAGE_SIZE = 100;

  private final UserIdentityService userIdentityService;
  private final KeycloakAdminService keycloakAdminService;
  private final UserSessionRepository userSessionRepository;
  private final SessionEventRepository sessionEventRepository;
  private final UserSessionMapper userSessionMapper;
  private final SessionEventMapper sessionEventMapper;
  private final AuditService auditService;
  private final TransactionTemplate transactionTemplate;
  private final AspenSessionProperties sessionProperties;
  private final Clock clock;
  private final MeterRegistry meterRegistry;

  @Override
  public PageResponse<UserSessionResponse> listMySessions(
      String keycloakSubject, String currentSid, int page, int size) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    List<UserSession> synced =
        fetchAndSyncActiveSessions(identity, SessionEventSource.IDENTITY_SERVICE, null);
    return paginateSessions(synced, currentSid, sessionProperties.exposeIpToOwner(), page, size);
  }

  @Override
  public UserSessionResponse getMyCurrentSession(String keycloakSubject, String currentSid) {
    if (currentSid == null || currentSid.isBlank()) {
      throw new ApiException(
          ErrorCode.RESOURCE_NOT_FOUND, "Current session identifier (sid) is unavailable");
    }
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    List<UserSession> synced =
        fetchAndSyncActiveSessions(identity, SessionEventSource.IDENTITY_SERVICE, null);
    String cleanSid = currentSid.strip();
    return synced.stream()
        .filter(session -> cleanSid.equals(session.getKeycloakSessionId()))
        .findFirst()
        .map(
            session ->
                userSessionMapper.toSafeResponse(
                    session, true, sessionProperties.exposeIpToOwner()))
        .orElseThrow(
            () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Current session not found"));
  }

  @Override
  public SessionRevocationResponse revokeMySession(
      String keycloakSubject, UUID sessionId, String correlationId) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    UserSession session =
        userSessionRepository
            .findByIdAndUserIdentityId(sessionId, identity.id())
            .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Session not found"));

    if (session.getStatus() == SessionStatus.REVOKED
        || session.getStatus() == SessionStatus.TERMINATED
        || session.getStatus() == SessionStatus.EXPIRED) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Session is already in terminal state " + session.getStatus());
    }

    boolean revoked;
    try {
      revoked = keycloakAdminService.revokeSession(session.getKeycloakSessionId());
    } catch (KeycloakOperationException ex) {
      recordRevocationMetric("OWN_SINGLE", "failure");
      recordSingleRevocationFailure(
          session.getId(),
          identity.id(),
          identity.id(),
          SessionEventSource.IDENTITY_SERVICE,
          ex.getSafeCode(),
          correlationId);
      throw ex;
    }

    Instant now = Instant.now(clock);
    if (!revoked) {
      transactionTemplate.executeWithoutResult(
          status -> {
            UserSession current = userSessionRepository.findById(session.getId()).orElseThrow();
            current.setStatus(SessionStatus.EXPIRED);
            current.setEndedAt(now);
            current.setUpdatedAt(now);
            userSessionRepository.saveAndFlush(current);
            sessionEventRepository.save(
                SessionEvent.builder()
                    .sessionId(current.getId())
                    .userIdentityId(identity.id())
                    .eventType(SessionEventType.SESSION_EXPIRED)
                    .result(SessionEventResult.SUCCESS)
                    .occurredAt(now)
                    .source(SessionEventSource.KEYCLOAK)
                    .actorIdentityId(identity.id())
                    .correlationId(correlationId)
                    .build());
          });
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Session is no longer active in Keycloak");
    }

    transactionTemplate.executeWithoutResult(
        status -> {
          UserSession current = userSessionRepository.findById(session.getId()).orElseThrow();
          current.setStatus(SessionStatus.REVOKED);
          current.setEndedAt(now);
          current.setUpdatedAt(now);
          userSessionRepository.saveAndFlush(current);
          sessionEventRepository.save(
              SessionEvent.builder()
                  .sessionId(current.getId())
                  .userIdentityId(identity.id())
                  .eventType(SessionEventType.SESSION_REVOKED)
                  .result(SessionEventResult.SUCCESS)
                  .occurredAt(now)
                  .source(SessionEventSource.IDENTITY_SERVICE)
                  .actorIdentityId(identity.id())
                  .correlationId(correlationId)
                  .build());
          auditService.recordSuccess(
              new AuditRecordCommand(
                  keycloakSubject,
                  AuditActorType.USER,
                  "SESSION_REVOKE_OWN",
                  "USER_SESSION",
                  current.getId().toString(),
                  "User revoked own session",
                  null,
                  Map.of("sessionId", current.getId().toString(), "revokedCount", 1),
                  correlationId));
        });

    recordRevocationMetric("OWN_SINGLE", "success");
    return new SessionRevocationResponse(identity.id(), 1, false, now);
  }

  @Override
  public SessionRevocationResponse revokeMyOtherSessions(
      String keycloakSubject, String currentSid, String correlationId) {
    if (currentSid == null || currentSid.isBlank()) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Current session identifier (sid) is required to preserve current session");
    }
    String cleanSid = currentSid.strip();
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);

    List<KeycloakUserSessionRepresentation> liveSessions;
    try {
      liveSessions = keycloakAdminService.listUserSessions(identity.keycloakUserId());
    } catch (KeycloakOperationException ex) {
      recordRevocationMetric("OWN_OTHERS", "failure");
      markUserActiveSessionsUnknown(
          identity.id(), SessionEventSource.IDENTITY_SERVICE, correlationId);
      throw ex;
    }

    int revokedCount = 0;
    List<String> revokedKcIds = new ArrayList<>();
    for (KeycloakUserSessionRepresentation live : liveSessions) {
      if (live.id() == null || cleanSid.equals(live.id())) {
        continue;
      }
      try {
        if (keycloakAdminService.revokeSession(live.id())) {
          revokedCount++;
          revokedKcIds.add(live.id());
        }
      } catch (KeycloakOperationException ex) {
        recordBatchRevocationFailure(
            identity.id(),
            identity.id(),
            live.id(),
            SessionEventSource.IDENTITY_SERVICE,
            ex.getSafeCode(),
            correlationId);
        throw ex;
      }
    }

    Instant now = Instant.now(clock);
    final int finalRevokedCount = revokedCount;
    transactionTemplate.executeWithoutResult(
        status -> {
          for (String kcId : revokedKcIds) {
            userSessionRepository
                .findByKeycloakSessionId(kcId)
                .ifPresent(
                    s -> {
                      s.setStatus(SessionStatus.REVOKED);
                      s.setEndedAt(now);
                      s.setUpdatedAt(now);
                      userSessionRepository.save(s);
                      sessionEventRepository.save(
                          SessionEvent.builder()
                              .sessionId(s.getId())
                              .userIdentityId(identity.id())
                              .eventType(SessionEventType.SESSION_REVOKED)
                              .result(SessionEventResult.SUCCESS)
                              .occurredAt(now)
                              .source(SessionEventSource.IDENTITY_SERVICE)
                              .actorIdentityId(identity.id())
                              .correlationId(correlationId)
                              .build());
                    });
          }
          auditService.recordSuccess(
              new AuditRecordCommand(
                  keycloakSubject,
                  AuditActorType.USER,
                  "SESSION_REVOKE_OWN_OTHERS",
                  "USER_IDENTITY",
                  identity.id().toString(),
                  "User revoked other active sessions",
                  null,
                  Map.of("revokedCount", finalRevokedCount, "scope", "OTHERS"),
                  correlationId));
        });

    recordRevocationMetric("OWN_OTHERS", "success");
    return new SessionRevocationResponse(identity.id(), finalRevokedCount, true, now);
  }

  @Override
  public PageResponse<UserSessionResponse> listUserSessionsForAdmin(
      UUID userId, String actorSubject, String correlationId, int page, int size) {
    UserIdentityAccountView target = userIdentityService.getAccountViewById(userId);
    List<UserSession> synced =
        target.keycloakUserId() == null || target.keycloakUserId().isBlank()
            ? List.of()
            : fetchAndSyncActiveSessions(target, SessionEventSource.ADMIN_ACTION, correlationId);

    auditService.recordSuccess(
        new AuditRecordCommand(
            actorSubject != null ? actorSubject : "SYSTEM",
            AuditActorType.USER,
            "ADMIN_SESSION_READ",
            "USER_IDENTITY",
            userId.toString(),
            "Administrative consultation of user active sessions",
            null,
            Map.of("targetUserId", userId.toString(), "scope", "ADMIN_SESSIONS"),
            correlationId));

    return paginateSessions(synced, null, true, page, size);
  }

  @Override
  public SessionRevocationResponse revokeUserSessionForAdmin(
      UUID userId, UUID sessionId, String actorSubject, String correlationId) {
    userIdentityService.getAccountViewById(userId);
    UUID actorIdentityId = resolveActorIdentityId(actorSubject);
    UserSession session =
        userSessionRepository
            .findByIdAndUserIdentityId(sessionId, userId)
            .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Session not found"));

    if (session.getStatus() == SessionStatus.REVOKED
        || session.getStatus() == SessionStatus.TERMINATED
        || session.getStatus() == SessionStatus.EXPIRED) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Session is already in terminal state " + session.getStatus());
    }

    boolean revoked;
    try {
      revoked = keycloakAdminService.revokeSession(session.getKeycloakSessionId());
    } catch (KeycloakOperationException ex) {
      recordRevocationMetric("ADMIN_SINGLE", "failure");
      recordSingleRevocationFailure(
          session.getId(),
          userId,
          actorIdentityId,
          SessionEventSource.ADMIN_ACTION,
          ex.getSafeCode(),
          correlationId);
      auditService.recordFailure(
          new AuditRecordCommand(
              actorSubject != null ? actorSubject : "SYSTEM",
              AuditActorType.USER,
              "ADMIN_SESSION_REVOKE",
              "USER_SESSION",
              session.getId().toString(),
              ex.getMessage(),
              null,
              Map.of(
                  "targetUserId",
                  userId.toString(),
                  "sessionId",
                  session.getId().toString(),
                  "errorCode",
                  ex.getSafeCode()),
              correlationId));
      throw ex;
    }

    Instant now = Instant.now(clock);
    if (!revoked) {
      transactionTemplate.executeWithoutResult(
          status -> {
            UserSession current = userSessionRepository.findById(session.getId()).orElseThrow();
            current.setStatus(SessionStatus.EXPIRED);
            current.setEndedAt(now);
            current.setUpdatedAt(now);
            userSessionRepository.saveAndFlush(current);
          });
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Session is no longer active in Keycloak");
    }

    transactionTemplate.executeWithoutResult(
        status -> {
          UserSession current = userSessionRepository.findById(session.getId()).orElseThrow();
          current.setStatus(SessionStatus.REVOKED);
          current.setEndedAt(now);
          current.setUpdatedAt(now);
          userSessionRepository.saveAndFlush(current);
          sessionEventRepository.save(
              SessionEvent.builder()
                  .sessionId(current.getId())
                  .userIdentityId(userId)
                  .eventType(SessionEventType.SESSION_REVOKED)
                  .result(SessionEventResult.SUCCESS)
                  .occurredAt(now)
                  .source(SessionEventSource.ADMIN_ACTION)
                  .actorIdentityId(actorIdentityId)
                  .correlationId(correlationId)
                  .build());
          auditService.recordSuccess(
              new AuditRecordCommand(
                  actorSubject != null ? actorSubject : "SYSTEM",
                  AuditActorType.USER,
                  "ADMIN_SESSION_REVOKE",
                  "USER_SESSION",
                  current.getId().toString(),
                  "Administrative revocation of user session",
                  null,
                  Map.of(
                      "targetUserId",
                      userId.toString(),
                      "sessionId",
                      current.getId().toString(),
                      "revokedCount",
                      1),
                  correlationId));
        });

    recordRevocationMetric("ADMIN_SINGLE", "success");
    return new SessionRevocationResponse(userId, 1, false, now);
  }

  @Override
  public SessionRevocationResponse revokeAllUserSessionsForAdmin(
      UUID userId, String actorSubject, String correlationId) {
    UserIdentityAccountView target = userIdentityService.getAccountViewById(userId);
    UUID actorIdentityId = resolveActorIdentityId(actorSubject);

    if (target.keycloakUserId() != null && !target.keycloakUserId().isBlank()) {
      try {
        keycloakAdminService.revokeSessions(target.keycloakUserId());
      } catch (KeycloakOperationException ex) {
        recordRevocationMetric("ADMIN_ALL", "failure");
        markUserActiveSessionsUnknown(userId, SessionEventSource.ADMIN_ACTION, correlationId);
        auditService.recordFailure(
            new AuditRecordCommand(
                actorSubject != null ? actorSubject : "SYSTEM",
                AuditActorType.USER,
                "ADMIN_SESSION_REVOKE_ALL",
                "USER_IDENTITY",
                userId.toString(),
                ex.getMessage(),
                null,
                Map.of("targetUserId", userId.toString(), "errorCode", ex.getSafeCode()),
                correlationId));
        throw ex;
      }
    }

    Instant now = Instant.now(clock);
    Integer revokedCount =
        transactionTemplate.execute(
            status -> {
              List<UserSession> openSessions =
                  userSessionRepository.findByUserIdentityIdAndStatusIn(
                      userId, List.of(SessionStatus.ACTIVE, SessionStatus.UNKNOWN));
              for (UserSession s : openSessions) {
                s.setStatus(SessionStatus.REVOKED);
                s.setEndedAt(now);
                s.setUpdatedAt(now);
                userSessionRepository.save(s);
              }
              sessionEventRepository.save(
                  SessionEvent.builder()
                      .sessionId(null)
                      .userIdentityId(userId)
                      .eventType(SessionEventType.SESSION_REVOKED)
                      .result(SessionEventResult.SUCCESS)
                      .occurredAt(now)
                      .source(SessionEventSource.ADMIN_ACTION)
                      .actorIdentityId(actorIdentityId)
                      .correlationId(correlationId)
                      .metadata(Map.of("scope", "ALL", "revokedCount", openSessions.size()))
                      .build());
              auditService.recordSuccess(
                  new AuditRecordCommand(
                      actorSubject != null ? actorSubject : "SYSTEM",
                      AuditActorType.USER,
                      "ADMIN_SESSION_REVOKE_ALL",
                      "USER_IDENTITY",
                      userId.toString(),
                      "Administrative global revocation of user sessions",
                      null,
                      Map.of(
                          "targetUserId",
                          userId.toString(),
                          "revokedCount",
                          openSessions.size(),
                          "scope",
                          "ALL"),
                      correlationId));
              return openSessions.size();
            });

    recordRevocationMetric("ADMIN_ALL", "success");
    return new SessionRevocationResponse(
        userId, revokedCount != null ? revokedCount : 0, false, now);
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<SessionEventResponse> getMyHistory(
      String keycloakSubject,
      Instant from,
      Instant to,
      SessionEventType eventType,
      int page,
      int size) {
    UserIdentityAccountView identity =
        userIdentityService.getActiveAccountViewByKeycloakSubject(keycloakSubject);
    return searchHistory(
        identity.id(), from, to, eventType, sessionProperties.exposeIpToOwner(), page, size);
  }

  @Override
  @Transactional
  public PageResponse<SessionEventResponse> getUserHistoryForAdmin(
      UUID userId,
      Instant from,
      Instant to,
      SessionEventType eventType,
      String actorSubject,
      String correlationId,
      int page,
      int size) {
    userIdentityService.getAccountViewById(userId);
    auditService.recordSuccess(
        new AuditRecordCommand(
            actorSubject != null ? actorSubject : "SYSTEM",
            AuditActorType.USER,
            "ADMIN_SESSION_HISTORY_READ",
            "USER_IDENTITY",
            userId.toString(),
            "Administrative consultation of user session history",
            null,
            Map.of("targetUserId", userId.toString(), "scope", "ADMIN_HISTORY"),
            correlationId));
    return searchHistory(userId, from, to, eventType, true, page, size);
  }

  @Override
  public void onGlobalSessionsRevoked(
      UUID userIdentityId,
      String actorSubject,
      boolean success,
      String correlationId,
      String reason) {
    UUID actorIdentityId = resolveActorIdentityId(actorSubject);
    Instant now = Instant.now(clock);
    transactionTemplate.executeWithoutResult(
        status -> {
          if (success) {
            List<UserSession> openSessions =
                userSessionRepository.findByUserIdentityIdAndStatusIn(
                    userIdentityId, List.of(SessionStatus.ACTIVE, SessionStatus.UNKNOWN));
            for (UserSession s : openSessions) {
              s.setStatus(SessionStatus.REVOKED);
              s.setEndedAt(now);
              s.setUpdatedAt(now);
              userSessionRepository.save(s);
            }
            sessionEventRepository.save(
                SessionEvent.builder()
                    .userIdentityId(userIdentityId)
                    .eventType(SessionEventType.SESSION_REVOKED)
                    .result(SessionEventResult.SUCCESS)
                    .occurredAt(now)
                    .source(SessionEventSource.ADMIN_ACTION)
                    .actorIdentityId(actorIdentityId)
                    .correlationId(correlationId)
                    .metadata(
                        Map.of("scope", "ACCOUNT_LIFECYCLE", "revokedCount", openSessions.size()))
                    .build());
          } else {
            List<UserSession> activeSessions =
                userSessionRepository.findByUserIdentityIdAndStatus(
                    userIdentityId, SessionStatus.ACTIVE);
            for (UserSession s : activeSessions) {
              s.setStatus(SessionStatus.UNKNOWN);
              s.setUpdatedAt(now);
              userSessionRepository.save(s);
            }
            sessionEventRepository.save(
                SessionEvent.builder()
                    .userIdentityId(userIdentityId)
                    .eventType(SessionEventType.SESSION_REVOCATION_FAILED)
                    .result(SessionEventResult.FAILURE)
                    .occurredAt(now)
                    .source(SessionEventSource.ADMIN_ACTION)
                    .actorIdentityId(actorIdentityId)
                    .correlationId(correlationId)
                    .metadata(Map.of("scope", "ACCOUNT_LIFECYCLE"))
                    .build());
          }
        });
  }

  private List<UserSession> fetchAndSyncActiveSessions(
      UserIdentityAccountView identity, SessionEventSource source, String correlationId) {
    List<KeycloakUserSessionRepresentation> liveSessions;
    try {
      liveSessions = keycloakAdminService.listUserSessions(identity.keycloakUserId());
    } catch (KeycloakOperationException ex) {
      markUserActiveSessionsUnknown(identity.id(), source, correlationId);
      throw ex;
    }

    return syncLiveSessionsInShortTx(identity.id(), liveSessions, source, correlationId);
  }

  List<UserSession> syncLiveSessionsInShortTx(
      UUID userIdentityId,
      List<KeycloakUserSessionRepresentation> liveSessions,
      SessionEventSource source,
      String correlationId) {
    List<UserSession> result =
        transactionTemplate.execute(
            status -> {
              Instant now = Instant.now(clock);
              Set<String> liveIds = new HashSet<>();
              List<UserSession> activeSessions = new ArrayList<>();

              for (KeycloakUserSessionRepresentation live : liveSessions) {
                if (live.id() == null || live.id().isBlank()) {
                  continue;
                }
                String kcSessionId = live.id().strip();
                liveIds.add(kcSessionId);
                UserSession session =
                    userSessionRepository
                        .findByKeycloakSessionId(kcSessionId)
                        .orElseGet(
                            () ->
                                UserSession.builder()
                                    .keycloakSessionId(kcSessionId)
                                    .userIdentityId(userIdentityId)
                                    .startedAt(live.startedAt() != null ? live.startedAt() : now)
                                    .createdAt(now)
                                    .build());
                session.setStatus(SessionStatus.ACTIVE);
                session.setLastSeenAt(live.lastAccessedAt() != null ? live.lastAccessedAt() : now);
                session.setEndedAt(null);
                // Watermark d'ordonnancement : la synchro d'autorité prime sur les événements
                // Keycloak plus anciens (ASP-ID-INC-10-014, RG-ID-INC-10-008/009).
                session.setLastEventAt(now);
                if (live.primaryClientId() != null) {
                  session.setClientId(truncate(live.primaryClientId(), 150));
                }
                InetAddress parsedIp = parseInet(live.ipAddress());
                if (parsedIp != null) {
                  session.setIpAddress(parsedIp);
                }
                session.setUpdatedAt(now);
                activeSessions.add(userSessionRepository.saveAndFlush(session));
              }

              List<UserSession> previouslyOpen =
                  userSessionRepository.findByUserIdentityIdAndStatusIn(
                      userIdentityId, List.of(SessionStatus.ACTIVE, SessionStatus.UNKNOWN));
              for (UserSession existing : previouslyOpen) {
                if (!liveIds.contains(existing.getKeycloakSessionId())) {
                  existing.setStatus(SessionStatus.EXPIRED);
                  existing.setEndedAt(now);
                  existing.setLastEventAt(now);
                  existing.setUpdatedAt(now);
                  userSessionRepository.save(existing);
                  sessionEventRepository.save(
                      SessionEvent.builder()
                          .sessionId(existing.getId())
                          .userIdentityId(userIdentityId)
                          .eventType(SessionEventType.SESSION_EXPIRED)
                          .result(SessionEventResult.SUCCESS)
                          .occurredAt(now)
                          .source(source)
                          .correlationId(correlationId)
                          .build());
                }
              }
              return activeSessions;
            });
    return result != null ? result : List.of();
  }

  void markUserActiveSessionsUnknown(
      UUID userIdentityId, SessionEventSource source, String correlationId) {
    transactionTemplate.executeWithoutResult(
        status -> {
          Instant now = Instant.now(clock);
          List<UserSession> activeSessions =
              userSessionRepository.findByUserIdentityIdAndStatus(
                  userIdentityId, SessionStatus.ACTIVE);
          for (UserSession session : activeSessions) {
            session.setStatus(SessionStatus.UNKNOWN);
            session.setUpdatedAt(now);
            userSessionRepository.save(session);
          }
          sessionEventRepository.save(
              SessionEvent.builder()
                  .userIdentityId(userIdentityId)
                  .eventType(SessionEventType.SESSION_STATE_UNKNOWN)
                  .result(SessionEventResult.UNKNOWN)
                  .occurredAt(now)
                  .source(source)
                  .correlationId(correlationId)
                  .metadata(Map.of("reason", "KEYCLOAK_UNAVAILABLE"))
                  .build());
        });
  }

  /**
   * Révoque les sessions projetées à la suite d'un <b>admin event</b> Keycloak (logout global
   * utilisateur, suppression utilisateur ou suppression de session) — GAP-SESS-02 : ces opérations
   * n'émettent aucun événement utilisateur {@code LOGOUT} et étaient invisibles pour la projection.
   *
   * @param kcSessionId {@code null} = toutes les sessions ouvertes de l'utilisateur (logout global
   *     ou suppression du compte) ; sinon la session Keycloak visée.
   * @return le nombre de sessions réellement passées à {@link SessionStatus#REVOKED}.
   */
  int revokeSessionsFromAdminEvent(
      UUID userIdentityId, String kcSessionId, Instant occurredAt, String correlationId) {
    Instant effectiveOccurredAt = occurredAt != null ? occurredAt : Instant.now(clock);
    return transactionTemplate.execute(
        status -> {
          Instant now = Instant.now(clock);
          List<UserSession> targets;
          if (kcSessionId != null && !kcSessionId.isBlank()) {
            targets =
                userSessionRepository
                    .findByKeycloakSessionId(kcSessionId.strip())
                    .filter(
                        session ->
                            session.getUserIdentityId().equals(userIdentityId)
                                && (session.getStatus() == SessionStatus.ACTIVE
                                    || session.getStatus() == SessionStatus.UNKNOWN))
                    .map(List::of)
                    .orElse(List.of());
          } else {
            targets =
                userSessionRepository.findByUserIdentityIdAndStatusIn(
                    userIdentityId, List.of(SessionStatus.ACTIVE, SessionStatus.UNKNOWN));
          }
          int revoked = 0;
          for (UserSession session : targets) {
            if (isStaleEvent(session, effectiveOccurredAt)) {
              continue;
            }
            session.setStatus(SessionStatus.REVOKED);
            session.setEndedAt(effectiveOccurredAt);
            session.setLastEventAt(effectiveOccurredAt);
            session.setUpdatedAt(now);
            userSessionRepository.save(session);
            sessionEventRepository.save(
                SessionEvent.builder()
                    .sessionId(session.getId())
                    .userIdentityId(userIdentityId)
                    .eventType(SessionEventType.SESSION_REVOKED)
                    .result(SessionEventResult.SUCCESS)
                    .occurredAt(effectiveOccurredAt)
                    .source(SessionEventSource.ADMIN_ACTION)
                    .correlationId(correlationId)
                    .metadata(Map.of("reason", "KEYCLOAK_ADMIN_EVENT"))
                    .build());
            revoked++;
          }
          return revoked;
        });
  }

  private static boolean isStaleEvent(UserSession session, Instant occurredAt) {
    return session.getLastEventAt() != null
        && occurredAt != null
        && occurredAt.isBefore(session.getLastEventAt());
  }

  /**
   * Métrique de propagation/révocation {@code ASP-ID-INC-12-016} : compteur {@code
   * aspen.session.revocations} tagué {@code scope} ({@code OWN_SINGLE}, {@code OWN_OTHERS}, {@code
   * ADMIN_SINGLE}, {@code ADMIN_ALL}) et {@code outcome} ({@code success}/{@code failure}).
   */
  private void recordRevocationMetric(String scope, String outcome) {
    meterRegistry
        .counter("aspen.session.revocations", "scope", scope, "outcome", outcome)
        .increment();
  }

  private void recordSingleRevocationFailure(
      UUID sessionId,
      UUID userIdentityId,
      UUID actorIdentityId,
      SessionEventSource source,
      String errorCode,
      String correlationId) {
    transactionTemplate.executeWithoutResult(
        status -> {
          Instant now = Instant.now(clock);
          userSessionRepository
              .findById(sessionId)
              .ifPresent(
                  s -> {
                    s.setStatus(SessionStatus.UNKNOWN);
                    s.setUpdatedAt(now);
                    userSessionRepository.save(s);
                  });
          sessionEventRepository.save(
              SessionEvent.builder()
                  .sessionId(sessionId)
                  .userIdentityId(userIdentityId)
                  .eventType(SessionEventType.SESSION_REVOCATION_FAILED)
                  .result(SessionEventResult.FAILURE)
                  .occurredAt(now)
                  .source(source)
                  .actorIdentityId(actorIdentityId)
                  .correlationId(correlationId)
                  .metadata(Map.of("errorCode", errorCode))
                  .build());
        });
  }

  private void recordBatchRevocationFailure(
      UUID userIdentityId,
      UUID actorIdentityId,
      String keycloakSessionId,
      SessionEventSource source,
      String errorCode,
      String correlationId) {
    transactionTemplate.executeWithoutResult(
        status -> {
          Instant now = Instant.now(clock);
          Optional<UserSession> sessionOpt =
              userSessionRepository.findByKeycloakSessionId(keycloakSessionId);
          UUID sessionId = null;
          if (sessionOpt.isPresent()) {
            UserSession s = sessionOpt.get();
            s.setStatus(SessionStatus.UNKNOWN);
            s.setUpdatedAt(now);
            userSessionRepository.save(s);
            sessionId = s.getId();
          }
          sessionEventRepository.save(
              SessionEvent.builder()
                  .sessionId(sessionId)
                  .userIdentityId(userIdentityId)
                  .eventType(SessionEventType.SESSION_REVOCATION_FAILED)
                  .result(SessionEventResult.FAILURE)
                  .occurredAt(now)
                  .source(source)
                  .actorIdentityId(actorIdentityId)
                  .correlationId(correlationId)
                  .metadata(Map.of("errorCode", errorCode))
                  .build());
        });
  }

  private PageResponse<SessionEventResponse> searchHistory(
      UUID userIdentityId,
      Instant from,
      Instant to,
      SessionEventType eventType,
      boolean includeIp,
      int page,
      int size) {
    int safePage = Math.max(0, page);
    int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);

    Specification<SessionEvent> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          predicates.add(cb.equal(root.get("userIdentityId"), userIdentityId));
          if (from != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
          }
          if (to != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("occurredAt"), to));
          }
          if (eventType != null) {
            predicates.add(cb.equal(root.get("eventType"), eventType));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    Page<SessionEventResponse> result =
        sessionEventRepository
            .findAll(
                spec,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "occurredAt")))
            .map(event -> sessionEventMapper.toSafeResponse(event, includeIp));
    return PageResponse.from(result);
  }

  private PageResponse<UserSessionResponse> paginateSessions(
      List<UserSession> sessions, String currentSid, boolean includeIp, int page, int size) {
    int safePage = Math.max(0, page);
    int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
    String cleanSid = currentSid != null && !currentSid.isBlank() ? currentSid.strip() : null;

    List<UserSessionResponse> sorted =
        sessions.stream()
            .sorted(
                Comparator.comparing(
                        (UserSession s) ->
                            s.getLastSeenAt() != null ? s.getLastSeenAt() : s.getStartedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(UserSession::getId))
            .map(
                s ->
                    userSessionMapper.toSafeResponse(
                        s,
                        cleanSid != null && cleanSid.equals(s.getKeycloakSessionId()),
                        includeIp))
            .toList();

    int start = Math.min(safePage * safeSize, sorted.size());
    int end = Math.min(start + safeSize, sorted.size());
    Page<UserSessionResponse> springPage =
        new PageImpl<>(
            sorted.subList(start, end), PageRequest.of(safePage, safeSize), sorted.size());
    return PageResponse.from(springPage);
  }

  private UUID resolveActorIdentityId(String actorSubject) {
    if (actorSubject == null || actorSubject.isBlank()) {
      return null;
    }
    return userIdentityService
        .findAccountViewByKeycloakSubject(actorSubject)
        .map(UserIdentityAccountView::id)
        .orElse(null);
  }

  static InetAddress parseInet(String rawIp) {
    if (rawIp == null || rawIp.isBlank()) {
      return null;
    }
    String clean = rawIp.strip();
    if (!clean.matches("^[0-9a-fA-F.:]+$")) {
      return null;
    }
    try {
      return InetAddress.getByName(clean);
    } catch (UnknownHostException ex) {
      return null;
    }
  }

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }
}
