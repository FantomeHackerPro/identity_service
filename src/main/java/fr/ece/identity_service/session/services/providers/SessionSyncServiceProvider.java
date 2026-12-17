package fr.ece.identity_service.session.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenSessionProperties;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.InboxEventStatus;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakAdminEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import fr.ece.identity_service.session.dtos.response.InboxEventResponse;
import fr.ece.identity_service.session.entities.InboxEvent;
import fr.ece.identity_service.session.entities.SessionEvent;
import fr.ece.identity_service.session.entities.SessionEventResult;
import fr.ece.identity_service.session.entities.SessionEventSource;
import fr.ece.identity_service.session.entities.SessionEventType;
import fr.ece.identity_service.session.entities.SessionPollCheckpoint;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.mapper.InboxEventMapper;
import fr.ece.identity_service.session.repository.InboxEventRepository;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.SessionPollCheckpointRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.session.services.KeycloakEventCatalogue;
import fr.ece.identity_service.session.services.KeycloakEventNormalizer;
import fr.ece.identity_service.session.services.SessionSyncService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import java.net.InetAddress;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestrateur d'ingestion des événements Keycloak, de réconciliation périodique (60 min) et de
 * purge de rétention ({@code P90D}) avec verrous PostgreSQL advisory lock.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionSyncServiceProvider implements SessionSyncService {

  private static final long EVENT_POLL_LOCK_KEY = 700_001L;
  private static final long RECONCILE_LOCK_KEY = 700_002L;
  private static final long PURGE_LOCK_KEY = 700_003L;
  private static final long INBOX_WORKER_LOCK_KEY = 700_004L;
  private static final String EVENT_CHECKPOINT_KEY = "KEYCLOAK_EVENTS";
  private static final int EVENT_PAGE_SIZE = 200;
  private static final int DEFAULT_PAGE_SIZE = 20;
  private static final int MAX_PAGE_SIZE = 100;
  private static final Set<String> INBOX_SORT_FIELDS =
      Set.of("createdAt", "updatedAt", "status", "eventType", "attemptCount", "receivedAt");

  /** Compteur harmonisé des événements Inbox ({@code ASP-ID-INC-10-015}, {@code WP-ID-031}). */
  static final String EVENTS_METRIC = "aspen.session.events";

  static final String INBOX_BACKLOG_METRIC = "aspen.session.inbox.backlog";

  private final AtomicLong inboxBacklog = new AtomicLong();

  private final KeycloakAdminService keycloakAdminService;
  private final UserIdentityService userIdentityService;
  private final UserSessionRepository userSessionRepository;
  private final SessionEventRepository sessionEventRepository;
  private final InboxEventRepository inboxEventRepository;
  private final SessionPollCheckpointRepository sessionPollCheckpointRepository;
  private final SessionServiceProvider sessionServiceProvider;
  private final AspenSessionProperties sessionProperties;
  private final TransactionTemplate transactionTemplate;
  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;
  private final KeycloakEventNormalizer eventNormalizer;
  private final InboxEventMapper inboxEventMapper;
  private final AuditService auditService;
  private final MeterRegistry meterRegistry;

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

  @Scheduled(
      fixedDelayString = "${aspen.session.inbox-worker-interval:PT30S}",
      initialDelayString = "PT45S")
  public void scheduledInboxWorker() {
    processDueInboxEvents();
  }

  /**
   * Worker Inbox dédié ({@code ASP-ID-INC-10-009}, {@code V18}) : draine les événements {@code
   * RECEIVED} non acquittés et les {@code FAILED} dont le backoff {@code next_attempt_at} est échu
   * ({@code attempt_count < inbox-max-attempts}), par lot borné sous {@code FOR UPDATE SKIP LOCKED}
   * + advisory lock — pipeline {@code processInboxReceipt} mutualisé, aucun appel Keycloak
   * (snapshot {@code payload} font foi).
   */
  @Override
  public int processDueInboxEvents() {
    Instant now = Instant.now(clock);
    // ASP-ID-INC-09-016 / WP-ID-070 : jauge de backlog Inbox réelle (file échue).
    inboxBacklog.set(
        inboxEventRepository.countDueEvents(now, sessionProperties.inboxMaxAttempts()));
    meterRegistry.gauge(INBOX_BACKLOG_METRIC, inboxBacklog);
    return executeWithSessionAdvisoryLock(INBOX_WORKER_LOCK_KEY, () -> drainDueInboxEvents(now));
  }

  /** Corps du worker Inbox, hors advisory lock — testable unitairement. */
  int drainDueInboxEvents(Instant now) {
    List<UUID> dueIds =
        transactionTemplate.execute(
            status ->
                inboxEventRepository.findDueIdsForUpdateSkipLocked(
                    now,
                    sessionProperties.inboxWorkerBatch(),
                    sessionProperties.inboxMaxAttempts()));
    if (dueIds == null || dueIds.isEmpty()) {
      return 0;
    }
    int processed = 0;
    for (UUID id : dueIds) {
      InboxEvent claimed = claimDueInboxEvent(id, now);
      if (claimed == null) {
        continue;
      }
      try {
        KeycloakEventNormalizer.NormalizedEvent normalized = normalizedFromPayload(claimed);
        if (processInboxReceipt(claimed, normalized)) {
          processed++;
        }
      } catch (ApiException ex) {
        log.warn("Inbox event {} is not replayable: {}", id, ex.getMessage());
        markInboxFailed(id, "UNREPLAYABLE_PAYLOAD", ex.getMessage());
      }
    }
    return processed;
  }

  /**
   * Claim d'un événement dû sous {@code FOR UPDATE SKIP LOCKED} ({@code ASP-ID-INC-10-010}) :
   * re-vérifie l'éligibilité (statut, backoff échu, tentatives restantes, payload rejouable),
   * incrémente {@code attempt_count} et lève le backoff avant traitement.
   */
  private InboxEvent claimDueInboxEvent(UUID id, Instant now) {
    return transactionTemplate.execute(
        status -> {
          Optional<InboxEvent> locked = inboxEventRepository.findByIdForUpdateSkipLocked(id);
          if (locked.isEmpty()) {
            return null;
          }
          InboxEvent inbox = locked.get();
          if (inbox.getStatus() == InboxEventStatus.PROCESSED
              || inbox.getPayload() == null
              || (inbox.getNextAttemptAt() != null && inbox.getNextAttemptAt().isAfter(now))
              || (inbox.getStatus() == InboxEventStatus.FAILED
                  && inbox.getAttemptCount() >= sessionProperties.inboxMaxAttempts())) {
            return null;
          }
          inbox.setAttemptCount(inbox.getAttemptCount() + 1);
          inbox.setNextAttemptAt(null);
          inbox.setUpdatedAt(now);
          return inboxEventRepository.save(inbox);
        });
  }

  @Override
  public int pollKeycloakEvents() {
    return executeWithSessionAdvisoryLock(EVENT_POLL_LOCK_KEY, this::ingestEventWindow);
  }

  /**
   * Fenêtre de polling paginée et chevauchante ({@code ASP-ID-INC-10-011/013}, {@code WP-ID-027}) :
   * parcours complet de toutes les pages {@code [windowFrom, today]} (taille {@value
   * #EVENT_PAGE_SIZE}, plafond {@code pollingMaxPages}), puis checkpoint durable {@code
   * session_poll_checkpoint} persisté <b>après</b> l'ingestion ({@code RG-ID-INC-10-010}). Les
   * événements des fenêtres chevauchantes sont dédupliqués par {@code dedup_key}.
   */
  int ingestEventWindow() {
    LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
    LocalDate windowFrom = today.minusDays(sessionProperties.pollingLookbackDays());
    int maxPages = sessionProperties.pollingMaxPages();
    int ingested = 0;
    long seen = 0;
    Instant maxEventTime = null;
    boolean scanComplete = false;

    try {
      for (int page = 0; page < maxPages; page++) {
        List<KeycloakUserEventRepresentation> events =
            keycloakAdminService.listUserEvents(
                windowFrom, today, page * EVENT_PAGE_SIZE, EVENT_PAGE_SIZE);
        if (events == null || events.isEmpty()) {
          scanComplete = true;
          break;
        }
        seen += events.size();
        // ASP-ID-INC-10-014 : réordonner chaque page par occurredAt avant ingestion.
        List<KeycloakUserEventRepresentation> ordered = orderByOccurredAt(events);
        for (KeycloakUserEventRepresentation event : ordered) {
          Instant occurred = event.occurredAt();
          if (occurred != null && (maxEventTime == null || occurred.isAfter(maxEventTime))) {
            maxEventTime = occurred;
          }
          if (ingestSingleEvent(event)) {
            ingested++;
          }
        }
        if (events.size() < EVENT_PAGE_SIZE) {
          scanComplete = true;
          break;
        }
      }
    } catch (KeycloakOperationException ex) {
      log.warn("Keycloak event polling failed code={}", ex.getSafeCode());
    }

    // GAP-SESS-02 : les révocations initiées côté admin Keycloak (logout global, suppression
    // utilisateur/session) n'émettent aucun événement utilisateur — elles sont tracées dans les
    // admin events et appliquées ici à la projection user_session.
    ingestAdminRevocationEvents(windowFrom, today);

    persistPollCheckpoint(windowFrom, today, maxEventTime, seen, scanComplete);
    return ingested;
  }

  /**
   * Applique à la projection les admin events à effet de révocation de session (même fenêtre
   * chevauchante que les événements utilisateur ; l'application est idempotente car seules les
   * sessions ACTIVE/UNKNOWN sont transitionnées).
   */
  private int ingestAdminRevocationEvents(LocalDate windowFrom, LocalDate windowTo) {
    int applied = 0;
    try {
      for (int page = 0; page < sessionProperties.pollingMaxPages(); page++) {
        List<KeycloakAdminEventRepresentation> events =
            keycloakAdminService.listAdminEvents(
                windowFrom, windowTo, page * EVENT_PAGE_SIZE, EVENT_PAGE_SIZE);
        if (events == null || events.isEmpty()) {
          break;
        }
        for (KeycloakAdminEventRepresentation event : events) {
          applied += applyAdminRevocation(event);
        }
        if (events.size() < EVENT_PAGE_SIZE) {
          break;
        }
      }
    } catch (KeycloakOperationException ex) {
      log.warn("Keycloak admin event polling failed code={}", ex.getSafeCode());
    }
    return applied;
  }

  /**
   * Traduit un admin event en révocation de projection : {@code users/{id}/logout} (ACTION) et
   * suppressions ({@code DELETE}) sur utilisateur ou session. Toute autre opération est ignorée.
   */
  private int applyAdminRevocation(KeycloakAdminEventRepresentation event) {
    String path = event.resourcePath();
    if (path == null || !path.startsWith("users/")) {
      return 0;
    }
    String operation = event.operationType();
    boolean logoutAll = "ACTION".equals(operation) && path.endsWith("/logout");
    boolean userDeleted =
        "DELETE".equals(operation) && path.chars().filter(c -> c == '/').count() == 1;
    String kcSessionId = null;
    if (!logoutAll && !userDeleted) {
      // DELETE users/{id}/sessions/{sessionId} : session individuelle.
      if (!"DELETE".equals(operation)) {
        return 0;
      }
      int sessionsIdx = path.indexOf("/sessions/");
      if (sessionsIdx < 0 || sessionsIdx + "/sessions/".length() >= path.length()) {
        return 0;
      }
      String candidate = path.substring(sessionsIdx + "/sessions/".length());
      if (candidate.contains("/")) {
        return 0;
      }
      kcSessionId = candidate;
    }
    String kcUserId = path.substring("users/".length()).split("/")[0];
    if (kcUserId.isBlank()) {
      return 0;
    }
    final String targetSessionId = kcSessionId;
    return userIdentityService
        .findAccountViewByKeycloakSubject(kcUserId)
        .map(
            identity ->
                sessionServiceProvider.revokeSessionsFromAdminEvent(
                    identity.id(), targetSessionId, event.occurredAt(), null))
        .orElse(0);
  }

  /**
   * Persiste le checkpoint de polling ({@code ASP-ID-INC-10-012}, {@code RG-ID-INC-10-010}) :
   * fenêtre balayée, plus ancien événement observé, volume et complétude — écrit uniquement après
   * la boucle d'ingestion. Un échec de checkpoint est journalisé sans interrompre le poll.
   */
  private void persistPollCheckpoint(
      LocalDate windowFrom,
      LocalDate windowTo,
      Instant maxEventTime,
      long eventsSeen,
      boolean complete) {
    try {
      transactionTemplate.executeWithoutResult(
          status -> {
            Instant now = Instant.now(clock);
            SessionPollCheckpoint checkpoint =
                sessionPollCheckpointRepository
                    .findByCheckpointKey(EVENT_CHECKPOINT_KEY)
                    .orElseGet(
                        () ->
                            SessionPollCheckpoint.builder()
                                .checkpointKey(EVENT_CHECKPOINT_KEY)
                                .createdAt(now)
                                .build());
            checkpoint.setWindowFrom(windowFrom);
            checkpoint.setWindowTo(windowTo);
            checkpoint.setMaxEventTime(maxEventTime);
            checkpoint.setEventsSeen(eventsSeen);
            checkpoint.setScanComplete(complete);
            checkpoint.setUpdatedAt(now);
            sessionPollCheckpointRepository.save(checkpoint);
          });
    } catch (RuntimeException ex) {
      log.error("Failed to persist session poll checkpoint", ex);
    }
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
              // ASP-ID-INC-09-015 / WP-ID-069 : les événements Inbox PROCESSED plus vieux que la
              // rétention d'historique sont purgés ; RECEIVED/FAILED conservés (reprise/admin).
              int deletedInbox = inboxEventRepository.deleteProcessedOlderThan(cutoff, 500);
              log.info(
                  "Purged expired session data cutoff={} events={} sessions={} inbox={}",
                  cutoff,
                  deletedEvents,
                  deletedSessions,
                  deletedInbox);
              return deletedEvents + deletedSessions + deletedInbox;
            });
    return deleted != null ? deleted : 0;
  }

  /**
   * Point d'entrée SPI ({@code ASP-ID-INC-10-006}, {@code WP-ID-026}) : chaque événement traverse
   * le même pipeline Inbox que le polling — normalisation {@code evenements-keycloak-v1.2},
   * réception durable dédupliquée, traitement, acquittement. Les doublons SPI/polling sont
   * neutralisés par {@code dedup_key} ({@code RG-ID-INC-10-006}).
   */
  @Override
  public int ingestPushedEvents(List<KeycloakUserEventRepresentation> events) {
    if (events == null || events.isEmpty()) {
      return 0;
    }
    int ingested = 0;
    // ASP-ID-INC-10-014 : un batch SPI peut arriver désordonné — trier par occurredAt.
    for (KeycloakUserEventRepresentation event : orderByOccurredAt(events)) {
      if (ingestSingleEvent(event)) {
        ingested++;
      }
    }
    return ingested;
  }

  /**
   * Trie une liste d'événements par {@code occurredAt} croissant ({@code null} en dernier, tri
   * stable). Ne mute pas la liste reçue.
   */
  private static List<KeycloakUserEventRepresentation> orderByOccurredAt(
      List<KeycloakUserEventRepresentation> events) {
    return events.stream()
        .sorted(
            java.util.Comparator.comparing(
                KeycloakUserEventRepresentation::occurredAt,
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
        .toList();
  }

  /**
   * Ingestion via l'Inbox persistante ({@code inbox_event}, {@code ASP-ID-INC-10-007/008}) :
   * réception durable dédupliquée → traitement → acquittement {@code PROCESSED}, échec ⇒ {@code
   * FAILED} rejouable au prochain poll.
   */
  boolean ingestSingleEvent(KeycloakUserEventRepresentation event) {
    KeycloakEventNormalizer.NormalizedEvent normalized = eventNormalizer.normalize(event);
    if (normalized == null) {
      countEventOutcome("ignored", null);
      return false;
    }
    String externalEventId = normalized.externalEventId();

    InboxEvent receipt =
        transactionTemplate.execute(
            status -> {
              Optional<InboxEvent> existing = inboxEventRepository.findByDedupKey(externalEventId);
              if (existing.isPresent()
                  && existing.get().getStatus() == InboxEventStatus.PROCESSED) {
                return null;
              }
              Instant now = Instant.now(clock);
              InboxEvent inbox =
                  existing.orElseGet(
                      () ->
                          InboxEvent.builder()
                              .dedupKey(externalEventId)
                              .source(SessionEventSource.KEYCLOAK)
                              .eventType(normalized.rawType())
                              .receivedAt(now)
                              .createdAt(now)
                              .build());
              inbox.setStatus(InboxEventStatus.RECEIVED);
              inbox.setAttemptCount(inbox.getAttemptCount() + 1);
              inbox.setLastErrorCode(null);
              inbox.setLastErrorMessage(null);
              inbox.setNextAttemptAt(null);
              // ASP-ID-INC-10-016 : snapshot normalisé persisté pour rejeu admin (V15).
              inbox.setPayload(payloadMap(normalized));
              inbox.setUpdatedAt(now);
              return inboxEventRepository.save(inbox);
            });
    if (receipt == null) {
      countEventOutcome("duplicate", normalized.type());
      return false;
    }

    return processInboxReceipt(receipt, normalized);
  }

  /**
   * Traitement commun réception → acquittement, partagé entre ingestion ({@code ingestSingleEvent})
   * et rejeu administrateur ({@code retryInboxEvent}, {@code ASP-ID-INC-10-016}) : résolution
   * identité → {@code session_event} + projection + {@code PROCESSED} atomique, échec ⇒ {@code
   * FAILED} rejouable. La {@code dedup_key} de la réception fait foi pour {@code external_event_id}
   * (barrière de déduplication).
   */
  private boolean processInboxReceipt(
      InboxEvent receipt, KeycloakEventNormalizer.NormalizedEvent normalized) {
    String externalEventId = receipt.getDedupKey();
    SessionEventType eventType = normalized.type();

    Optional<UserIdentityAccountView> identityOpt =
        userIdentityService.findAccountViewByKeycloakSubject(normalized.userId());
    if (identityOpt.isEmpty()) {
      countEventOutcome("failed", eventType);
      markInboxFailed(receipt.getId(), "UNKNOWN_IDENTITY", "No identity for Keycloak subject");
      return false;
    }
    UUID identityId = identityOpt.get().id();

    Instant occurredAt = normalized.occurredAt();
    SessionEventResult result = normalized.result();
    InetAddress ip = SessionServiceProvider.parseInet(normalized.ipAddress());
    String userAgent = normalized.userAgent();
    java.util.concurrent.atomic.AtomicBoolean staleProjection =
        new java.util.concurrent.atomic.AtomicBoolean(false);

    try {
      Boolean saved =
          transactionTemplate.execute(
              status -> {
                if (sessionEventRepository.existsByExternalEventId(externalEventId)) {
                  markInboxProcessed(receipt.getId());
                  return false;
                }
                Instant now = Instant.now(clock);
                SessionUpsert upsert =
                    upsertSessionFromEvent(normalized, identityId, occurredAt, ip, userAgent, now);
                staleProjection.set(upsert.stale());

                sessionEventRepository.saveAndFlush(
                    SessionEvent.builder()
                        .sessionId(upsert.sessionId())
                        .userIdentityId(identityId)
                        .externalEventId(externalEventId)
                        .eventType(eventType)
                        .result(result)
                        .occurredAt(occurredAt)
                        .source(SessionEventSource.KEYCLOAK)
                        .ipAddress(ip)
                        .userAgent(userAgent)
                        .metadata(eventMetadata(normalized.metadata(), upsert))
                        .build());
                markInboxProcessed(receipt.getId());
                return true;
              });
      if (Boolean.TRUE.equals(saved)) {
        countEventOutcome(staleProjection.get() ? "stale" : "processed", eventType);
        return true;
      }
      countEventOutcome("duplicate", eventType);
      return false;
    } catch (DataIntegrityViolationException duplicateEx) {
      countEventOutcome("failed", eventType);
      markInboxFailed(receipt.getId(), "PERSISTENCE_CONFLICT", "Concurrent duplicate event");
      return false;
    } catch (RuntimeException ex) {
      countEventOutcome("failed", eventType);
      markInboxFailed(receipt.getId(), safeErrorCode(ex), safeErrorMessage(ex));
      return false;
    }
  }

  @Override
  public PageResponse<InboxEventResponse> searchInboxEvents(
      String status, Instant from, Instant to, int page, int size, String sortParam) {
    InboxEventStatus parsedStatus = null;
    if (status != null && !status.isBlank()) {
      try {
        parsedStatus = InboxEventStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException ex) {
        throw new ApiException(
            ErrorCode.VALIDATION_ERROR, "Unsupported inbox event status: " + status);
      }
    }
    final InboxEventStatus statusFilter = parsedStatus;
    int safePage = Math.max(0, page);
    int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
    Sort sort = parseInboxSort(sortParam);

    Specification<InboxEvent> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (statusFilter != null) {
            predicates.add(cb.equal(root.get("status"), statusFilter));
          }
          if (from != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("receivedAt"), from));
          }
          if (to != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("receivedAt"), to));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };

    Page<InboxEventResponse> result =
        inboxEventRepository
            .findAll(spec, PageRequest.of(safePage, safeSize, sort))
            .map(inboxEventMapper::toResponse);
    return PageResponse.from(result);
  }

  @Override
  public InboxEventResponse getInboxEvent(UUID id) {
    InboxEvent inbox =
        inboxEventRepository
            .findById(id)
            .orElseThrow(
                () -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Inbox event not found"));
    return inboxEventMapper.toResponse(inbox);
  }

  /**
   * Rejeu contrôlé d'un événement Inbox en échec ({@code ASP-ID-INC-10-016}, {@code
   * RG-ID-INC-10-013}) : claim {@code FAILED → RECEIVED} sous {@code FOR UPDATE SKIP LOCKED},
   * re-traitement du snapshot {@code payload} (V15) hors transaction, acquittement {@code
   * PROCESSED}/{@code FAILED} selon le résultat — audité. Aucun appel Keycloak : le payload
   * normalisé persisté fait foi.
   */
  @Override
  public InboxEventResponse retryInboxEvent(UUID id, String actorSubject, String correlationId) {
    String actor = actorSubject != null && !actorSubject.isBlank() ? actorSubject : "SYSTEM";
    InboxEvent claimed =
        transactionTemplate.execute(
            status -> {
              Optional<InboxEvent> locked = inboxEventRepository.findByIdForUpdateSkipLocked(id);
              if (locked.isEmpty()) {
                if (inboxEventRepository.existsById(id)) {
                  throw new ApiException(
                      ErrorCode.INVALID_STATE_TRANSITION,
                      "Inbox event is currently locked or in progress");
                }
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Inbox event not found");
              }
              InboxEvent inbox = locked.get();
              if (inbox.getStatus() != InboxEventStatus.FAILED) {
                throw new ApiException(
                    ErrorCode.INVALID_STATE_TRANSITION, "Inbox event is not retryable");
              }
              // Validation anticipée du snapshot — rollback propre si non rejouable.
              normalizedFromPayload(inbox);
              Instant now = Instant.now(clock);
              inbox.setStatus(InboxEventStatus.RECEIVED);
              inbox.setAttemptCount(inbox.getAttemptCount() + 1);
              inbox.setLastErrorCode(null);
              inbox.setLastErrorMessage(null);
              inbox.setNextAttemptAt(null);
              inbox.setUpdatedAt(now);
              return inboxEventRepository.save(inbox);
            });
    if (claimed == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to claim inbox event for retry");
    }

    KeycloakEventNormalizer.NormalizedEvent normalized = normalizedFromPayload(claimed);
    boolean processed = processInboxReceipt(claimed, normalized);

    InboxEvent updated = inboxEventRepository.findById(id).orElse(claimed);
    auditService.recordSuccess(
        new AuditRecordCommand(
            actor,
            AuditActorType.USER,
            "INBOX_EVENT_RETRY",
            "INBOX_EVENT",
            id.toString(),
            null,
            Map.of("status", InboxEventStatus.FAILED.name()),
            Map.of(
                "status", updated.getStatus().name(),
                "attemptCount", updated.getAttemptCount(),
                "processed", processed),
            correlationId));
    return inboxEventMapper.toResponse(updated);
  }

  private Sort parseInboxSort(String sortParam) {
    if (sortParam == null || sortParam.isBlank()) {
      return Sort.by(Sort.Direction.DESC, "createdAt");
    }
    String[] parts = sortParam.split(",");
    String field = parts[0].strip();
    if (!INBOX_SORT_FIELDS.contains(field)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unsupported sort field: " + field);
    }
    Sort.Direction direction = Sort.Direction.DESC;
    if (parts.length > 1 && !parts[1].isBlank()) {
      String rawDir = parts[1].strip().toUpperCase(Locale.ROOT);
      if ("ASC".equals(rawDir)) {
        direction = Sort.Direction.ASC;
      } else if (!"DESC".equals(rawDir)) {
        throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unsupported sort direction");
      }
    }
    return Sort.by(direction, field);
  }

  /**
   * Snapshot normalisé persisté à la réception ({@code V15}, aucun secret — {@code
   * RG-ID-INC-10-012}) : champs du contrat {@code evenements-keycloak-v1.2} nécessaires au rejeu.
   */
  private static Map<String, Object> payloadMap(
      KeycloakEventNormalizer.NormalizedEvent normalized) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("contractVersion", KeycloakEventCatalogue.CATALOGUE_VERSION);
    payload.put("rawType", normalized.rawType());
    payload.put("type", normalized.type() != null ? normalized.type().name() : null);
    payload.put("userId", normalized.userId());
    payload.put("sessionId", normalized.sessionId());
    payload.put("clientId", normalized.clientId());
    payload.put(
        "occurredAt", normalized.occurredAt() != null ? normalized.occurredAt().toString() : null);
    payload.put("ipAddress", normalized.ipAddress());
    payload.put("userAgent", normalized.userAgent());
    payload.put("result", normalized.result() != null ? normalized.result().name() : null);
    payload.put("metadata", normalized.metadata());
    return payload;
  }

  /**
   * Reconstruit l'événement normalisé depuis le snapshot {@code payload} ; {@code externalEventId}
   * = {@code dedup_key} de la réception (barrière de déduplication). {@code
   * INVALID_STATE_TRANSITION} si le snapshot est absent ou incomplet (lignes antérieures à V15).
   */
  @SuppressWarnings("unchecked")
  private static KeycloakEventNormalizer.NormalizedEvent normalizedFromPayload(InboxEvent inbox) {
    try {
      Map<String, Object> payload = inbox.getPayload();
      if (payload == null) {
        throw new IllegalStateException("missing payload");
      }
      SessionEventType type = SessionEventType.valueOf(String.valueOf(payload.get("type")));
      Object resultRaw = payload.get("result");
      SessionEventResult result =
          resultRaw != null ? SessionEventResult.valueOf(String.valueOf(resultRaw)) : null;
      String occurredRaw = (String) payload.get("occurredAt");
      Instant occurredAt = occurredRaw != null ? Instant.parse(occurredRaw) : null;
      String userId = (String) payload.get("userId");
      if (userId == null || userId.isBlank() || occurredAt == null || type == null) {
        throw new IllegalStateException("incomplete payload");
      }
      // Version incompatible détectée (INC-18-050) : un snapshot d'un autre contrat majeur
      // n'est pas rejouable ; absent = ligne antérieure à l'introduction du champ (compatible).
      Object contractVersion = payload.get("contractVersion");
      if (contractVersion != null
          && !contractMajor(String.valueOf(contractVersion))
              .equals(contractMajor(KeycloakEventCatalogue.CATALOGUE_VERSION))) {
        throw new IllegalStateException("incompatible contract version");
      }
      Object metadata = payload.get("metadata");
      return new KeycloakEventNormalizer.NormalizedEvent(
          (String) payload.get("rawType"),
          type,
          inbox.getDedupKey(),
          userId,
          (String) payload.get("sessionId"),
          (String) payload.get("clientId"),
          occurredAt,
          (String) payload.get("ipAddress"),
          (String) payload.get("userAgent"),
          result,
          metadata instanceof Map ? (Map<String, Object>) metadata : null);
    } catch (RuntimeException ex) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION, "Inbox event payload is not replayable");
    }
  }

  /** Extrait le segment majeur d'une version de contrat {@code <nom>-v<MAJEUR>.<mineur>}. */
  private static String contractMajor(String version) {
    int v = version.lastIndexOf('v');
    if (v < 0 || v + 1 >= version.length()) {
      return version;
    }
    String rest = version.substring(v + 1);
    int dot = rest.indexOf('.');
    return dot >= 0 ? rest.substring(0, dot) : rest;
  }

  private void countEventOutcome(String outcome, SessionEventType type) {
    meterRegistry
        .counter(EVENTS_METRIC, "outcome", outcome, "type", type != null ? type.name() : "UNKNOWN")
        .increment();
  }

  private void markInboxProcessed(UUID inboxEventId) {
    transactionTemplate.executeWithoutResult(
        status ->
            inboxEventRepository
                .findById(inboxEventId)
                .ifPresent(
                    inbox -> {
                      Instant now = Instant.now(clock);
                      inbox.setStatus(InboxEventStatus.PROCESSED);
                      inbox.setProcessedAt(now);
                      inbox.setNextAttemptAt(null);
                      inbox.setUpdatedAt(now);
                      inboxEventRepository.save(inbox);
                    }));
  }

  private void markInboxFailed(UUID inboxEventId, String errorCode, String errorMessage) {
    transactionTemplate.executeWithoutResult(
        status ->
            inboxEventRepository
                .findById(inboxEventId)
                .ifPresent(
                    inbox -> {
                      Instant now = Instant.now(clock);
                      inbox.setStatus(InboxEventStatus.FAILED);
                      inbox.setLastErrorCode(truncate(errorCode, 100));
                      inbox.setLastErrorMessage(truncate(errorMessage, 500));
                      inbox.setNextAttemptAt(nextRetryAt(now, inbox.getAttemptCount()));
                      inbox.setUpdatedAt(now);
                      inboxEventRepository.save(inbox);
                    }));
  }

  /**
   * Backoff exponentiel borné des reprises Inbox ({@code ASP-ID-INC-10-010}, {@code V18}) : {@code
   * base * 2^(attemptCount-1)} plafonné à {@code inbox-backoff-max}.
   */
  private Instant nextRetryAt(Instant now, int attemptCount) {
    int shift = Math.min(Math.max(attemptCount - 1, 0), 20);
    java.time.Duration delay = sessionProperties.inboxBackoffBase().multipliedBy(1L << shift);
    java.time.Duration max = sessionProperties.inboxBackoffMax();
    if (delay.compareTo(max) > 0) {
      delay = max;
    }
    return now.plus(delay);
  }

  private static String safeErrorCode(RuntimeException ex) {
    return ex.getClass().getSimpleName();
  }

  private static String safeErrorMessage(RuntimeException ex) {
    String message = ex.getMessage();
    return message != null ? message : ex.getClass().getSimpleName();
  }

  /**
   * Moteur de conflits d'ordonnancement ({@code ASP-ID-INC-10-014}, {@code WP-ID-030}) : chaque
   * {@code user_session} porte un watermark {@code last_event_at} = {@code occurredAt} du dernier
   * événement appliqué. Un événement plus ancien ({@code occurredAt < lastEventAt}) est <b>ignoré
   * pour la projection</b> mais reste tracé dans {@code session_event} avec le motif {@code
   * STALE_EVENT} ({@code RG-ID-INC-10-008/014}) — il n'écrase jamais un état plus récent. Les types
   * {@code SESSION_CREATED}/{@code SESSION_REVOKED} ({@code USER_SESSION_CREATE/DELETE}, {@code
   * REMOVE_SESSION}) sont désormais appliqués à la projection comme {@code LOGIN}/{@code LOGOUT}.
   * En l'absence de version fiable, la réconciliation périodique interroge Keycloak (source
   * d'autorité, {@code RG-ID-INC-10-009}).
   */
  private SessionUpsert upsertSessionFromEvent(
      KeycloakEventNormalizer.NormalizedEvent normalized,
      UUID identityId,
      Instant occurredAt,
      InetAddress ip,
      String userAgent,
      Instant now) {
    SessionEventType type = normalized.type();
    // INC-14-017 (WP-ID-040, DEC-IMPL-45) : credential modifié → révocation de TOUTES les
    // sessions ACTIVE de l'utilisateur, indépendamment du sessionId porté par l'événement.
    if (type == SessionEventType.CREDENTIAL_UPDATED) {
      return revokeAllActiveSessions(identityId, occurredAt, now);
    }
    if (normalized.sessionId() == null) {
      return new SessionUpsert(null, false, false);
    }
    boolean activating =
        type == SessionEventType.SESSION_CREATED
            || (type == SessionEventType.LOGIN
                && normalized.result() == SessionEventResult.SUCCESS);
    boolean revoking = type == SessionEventType.LOGOUT || type == SessionEventType.SESSION_REVOKED;
    if (!activating && !revoking) {
      return new SessionUpsert(null, false, false);
    }

    String kcSessionId = normalized.sessionId();
    Optional<UserSession> existing = userSessionRepository.findByKeycloakSessionId(kcSessionId);
    if (existing.isPresent()) {
      UserSession session = existing.get();
      if (isStale(session, occurredAt)) {
        return new SessionUpsert(session.getId(), false, true);
      }
      if (activating) {
        session.setStatus(SessionStatus.ACTIVE);
        session.setLastSeenAt(occurredAt);
        session.setEndedAt(null);
        if (normalized.clientId() != null) {
          session.setClientId(truncate(normalized.clientId(), 150));
        }
        if (ip != null) {
          session.setIpAddress(ip);
        }
        if (userAgent != null) {
          session.setUserAgent(userAgent);
        }
      } else {
        // ASP-ID-INC-12-005 : LOGOUT = fin naturelle (TERMINATED) ; SESSION_REVOKED =
        // révocation administrative/Security (REVOKED).
        session.setStatus(
            type == SessionEventType.LOGOUT ? SessionStatus.TERMINATED : SessionStatus.REVOKED);
        session.setEndedAt(occurredAt);
      }
      session.setLastEventAt(occurredAt);
      session.setUpdatedAt(now);
      return new SessionUpsert(userSessionRepository.saveAndFlush(session).getId(), true, false);
    }

    // Session jamais vue localement : un événement de fin ne crée pas de projection orpheline —
    // la réconciliation (source d'autorité) tranchera si elle existe côté Keycloak.
    if (revoking) {
      return new SessionUpsert(null, false, false);
    }
    UserSession session =
        UserSession.builder()
            .keycloakSessionId(kcSessionId)
            .userIdentityId(identityId)
            .startedAt(occurredAt)
            .status(SessionStatus.ACTIVE)
            .lastSeenAt(occurredAt)
            .lastEventAt(occurredAt)
            .createdAt(now)
            .build();
    if (normalized.clientId() != null) {
      session.setClientId(truncate(normalized.clientId(), 150));
    }
    if (ip != null) {
      session.setIpAddress(ip);
    }
    if (userAgent != null) {
      session.setUserAgent(userAgent);
    }
    session.setUpdatedAt(now);
    return new SessionUpsert(userSessionRepository.saveAndFlush(session).getId(), true, false);
  }

  /**
   * INC-14-017 (WP-ID-040, {@code DEC-IMPL-45}) : un événement credential Keycloak ({@code
   * UPDATE_PASSWORD}/{@code UPDATE_CREDENTIAL}) révoque <b>toutes</b> les sessions {@code ACTIVE}
   * de l'utilisateur — y compris la session à l'origine du changement — pour imposer une
   * ré-authentification complète après rotation du secret. Les sessions déjà {@code
   * TERMINATED}/{@code REVOKED}/{@code EXPIRED} ne sont pas touchées ; le watermark {@code
   * last_event_at} protège chaque session contre un événement credential plus ancien que son
   * dernier événement appliqué (même règle {@code STALE_EVENT}). Le {@code session_event} associé
   * porte {@code session_id = NULL} (événement au niveau utilisateur).
   */
  private SessionUpsert revokeAllActiveSessions(UUID identityId, Instant occurredAt, Instant now) {
    List<UserSession> activeSessions =
        userSessionRepository.findByUserIdentityIdAndStatusIn(
            identityId, List.of(SessionStatus.ACTIVE));
    int revoked = 0;
    for (UserSession session : activeSessions) {
      if (isStale(session, occurredAt)) {
        continue;
      }
      session.setStatus(SessionStatus.REVOKED);
      session.setEndedAt(occurredAt);
      session.setLastEventAt(occurredAt);
      session.setUpdatedAt(now);
      userSessionRepository.save(session);
      revoked++;
    }
    return new SessionUpsert(null, revoked > 0, false);
  }

  private static boolean isStale(UserSession session, Instant occurredAt) {
    return session.getLastEventAt() != null
        && occurredAt != null
        && occurredAt.isBefore(session.getLastEventAt());
  }

  /**
   * Métadonnées de l'événement persisté : copie des métadonnées normalisées enrichie du motif
   * d'ignorance lorsque la projection a été préservée ({@code RG-ID-INC-10-014}).
   */
  private static Map<String, Object> eventMetadata(
      Map<String, Object> normalizedMetadata, SessionUpsert upsert) {
    Map<String, Object> metadata =
        normalizedMetadata != null
            ? new java.util.HashMap<>(normalizedMetadata)
            : new java.util.HashMap<>();
    if (upsert.stale()) {
      metadata.put("applied", false);
      metadata.put("ignoreReason", "STALE_EVENT");
    }
    return metadata;
  }

  /** Résultat de l'upsert de projection : session ciblée, application effective, obsolescence. */
  private record SessionUpsert(UUID sessionId, boolean applied, boolean stale) {}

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

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }
}
