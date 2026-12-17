package fr.ece.identity_service.session.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenSessionProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.InboxEventStatus;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakAdminEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.session.entities.InboxEvent;
import fr.ece.identity_service.session.entities.SessionEvent;
import fr.ece.identity_service.session.entities.SessionPollCheckpoint;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.mapper.InboxEventMapperImpl;
import fr.ece.identity_service.session.repository.InboxEventRepository;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.SessionPollCheckpointRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import fr.ece.identity_service.session.services.KeycloakEventNormalizer;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

class SessionSyncServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-16T02:00:00Z");

  private KeycloakAdminService keycloakAdminService;
  private UserIdentityService userIdentityService;
  private UserSessionRepository userSessionRepository;
  private SessionEventRepository sessionEventRepository;
  private InboxEventRepository inboxEventRepository;
  private SessionPollCheckpointRepository sessionPollCheckpointRepository;
  private SessionServiceProvider sessionServiceProvider;
  private AuditService auditService;
  private MeterRegistry meterRegistry;
  private SessionSyncServiceProvider provider;
  private TransactionTemplate txTemplate;

  @BeforeEach
  void setUp() {
    keycloakAdminService = mock(KeycloakAdminService.class);
    userIdentityService = mock(UserIdentityService.class);
    userSessionRepository = mock(UserSessionRepository.class);
    sessionEventRepository = mock(SessionEventRepository.class);
    inboxEventRepository = mock(InboxEventRepository.class);
    sessionPollCheckpointRepository = mock(SessionPollCheckpointRepository.class);
    sessionServiceProvider = mock(SessionServiceProvider.class);
    auditService = mock(AuditService.class);
    meterRegistry = new SimpleMeterRegistry();

    txTemplate =
        new TransactionTemplate(
            new PlatformTransactionManager() {
              @Override
              public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
              }

              @Override
              public void commit(TransactionStatus status) {}

              @Override
              public void rollback(TransactionStatus status) {}
            });

    provider =
        new SessionSyncServiceProvider(
            keycloakAdminService,
            userIdentityService,
            userSessionRepository,
            sessionEventRepository,
            inboxEventRepository,
            sessionPollCheckpointRepository,
            sessionServiceProvider,
            new AspenSessionProperties(
                Duration.ofDays(90),
                Duration.ofMinutes(60),
                Duration.ofMinutes(1),
                false,
                false,
                1,
                10,
                Duration.ofSeconds(30),
                100,
                Duration.ofMinutes(1),
                Duration.ofHours(1),
                20,
                Duration.ofSeconds(90)),
            txTemplate,
            mock(JdbcTemplate.class),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            new KeycloakEventNormalizer(Clock.fixed(FIXED_NOW, ZoneOffset.UTC)),
            new InboxEventMapperImpl(),
            auditService,
            meterRegistry);
  }

  @Test
  void shouldReceiveProcessAndAcknowledgeInboxEvent() {
    UUID identityId = UUID.randomUUID();
    InboxEvent receipt = newReceipt();
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(inboxEventRepository.findByDedupKey("evt-100"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(receipt));
    when(inboxEventRepository.save(any(InboxEvent.class)))
        .thenAnswer(
            inv -> {
              InboxEvent saved = inv.getArgument(0);
              receipt.setStatus(saved.getStatus());
              receipt.setAttemptCount(saved.getAttemptCount());
              receipt.setLastErrorCode(saved.getLastErrorCode());
              receipt.setLastErrorMessage(saved.getLastErrorMessage());
              receipt.setReceivedAt(saved.getReceivedAt());
              receipt.setProcessedAt(saved.getProcessedAt());
              return receipt;
            });
    when(inboxEventRepository.findById(receipt.getId())).thenReturn(Optional.of(receipt));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-1")).thenReturn(Optional.empty());
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId("evt-100")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested = provider.ingestSingleEvent(loginEvent());

    assertThat(ingested).isTrue();
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(receipt.getAttemptCount()).isEqualTo(1);
    assertThat(receipt.getProcessedAt()).isEqualTo(FIXED_NOW);
    verify(sessionEventRepository).saveAndFlush(any(SessionEvent.class));
    // ASP-ID-INC-10-015 : métrique harmonisée outcome=processed, tag type=LOGIN.
    var counter =
        meterRegistry
            .find("aspen.session.events")
            .tags("outcome", "processed", "type", "LOGIN")
            .counter();
    assertThat(counter).isNotNull();
    assertThat(counter.count()).isEqualTo(1);
  }

  @Test
  void shouldSkipEventAlreadyProcessedInInbox() {
    InboxEvent processed = newReceipt();
    processed.setStatus(InboxEventStatus.PROCESSED);
    when(inboxEventRepository.findByDedupKey("evt-100")).thenReturn(Optional.of(processed));

    boolean ingested = provider.ingestSingleEvent(loginEvent());

    assertThat(ingested).isFalse();
    verify(userIdentityService, never()).findAccountViewByKeycloakSubject(any());
    verify(sessionEventRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldMarkInboxFailedWhenIdentityIsUnknown() {
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.empty());
    InboxEvent receipt = newReceipt();
    when(inboxEventRepository.findByDedupKey("evt-100"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(receipt));
    when(inboxEventRepository.save(any(InboxEvent.class)))
        .thenAnswer(
            inv -> {
              InboxEvent saved = inv.getArgument(0);
              receipt.setStatus(saved.getStatus());
              receipt.setAttemptCount(saved.getAttemptCount());
              receipt.setLastErrorCode(saved.getLastErrorCode());
              receipt.setLastErrorMessage(saved.getLastErrorMessage());
              receipt.setReceivedAt(saved.getReceivedAt());
              receipt.setProcessedAt(saved.getProcessedAt());
              return receipt;
            });
    when(inboxEventRepository.findById(receipt.getId())).thenReturn(Optional.of(receipt));

    boolean ingested = provider.ingestSingleEvent(loginEvent());

    assertThat(ingested).isFalse();
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.FAILED);
    assertThat(receipt.getLastErrorCode()).isEqualTo("UNKNOWN_IDENTITY");
    assertThat(receipt.getAttemptCount()).isEqualTo(1);
    verify(sessionEventRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldMarkInboxFailedWhenProcessingThrows() {
    UUID identityId = UUID.randomUUID();
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    InboxEvent receipt = newReceipt();
    when(inboxEventRepository.findByDedupKey("evt-100"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(receipt));
    when(inboxEventRepository.save(any(InboxEvent.class)))
        .thenAnswer(
            inv -> {
              InboxEvent saved = inv.getArgument(0);
              receipt.setStatus(saved.getStatus());
              receipt.setAttemptCount(saved.getAttemptCount());
              receipt.setLastErrorCode(saved.getLastErrorCode());
              receipt.setLastErrorMessage(saved.getLastErrorMessage());
              receipt.setReceivedAt(saved.getReceivedAt());
              receipt.setProcessedAt(saved.getProcessedAt());
              return receipt;
            });
    when(inboxEventRepository.findById(receipt.getId())).thenReturn(Optional.of(receipt));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-1")).thenReturn(Optional.empty());
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId("evt-100")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenThrow(new RuntimeException("db write failed"));

    boolean ingested = provider.ingestSingleEvent(loginEvent());

    assertThat(ingested).isFalse();
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.FAILED);
    assertThat(receipt.getLastErrorCode()).isEqualTo("RuntimeException");
    verify(sessionEventRepository).saveAndFlush(any(SessionEvent.class));
  }

  @Test
  void shouldCountOnlyIngestedEventsInPushedBatch() {
    // ASP-ID-INC-10-006 / WP-ID-026 : lot SPI — les événements hors catalogue sont ignorés,
    // seuls les événements réellement ingérés comptent.
    UUID identityId = UUID.randomUUID();
    InboxEvent receipt = newReceipt();
    receipt.setDedupKey("evt-200");
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-2"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(inboxEventRepository.findByDedupKey("evt-200"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(receipt));
    when(inboxEventRepository.save(any(InboxEvent.class)))
        .thenAnswer(
            inv -> {
              InboxEvent saved = inv.getArgument(0);
              receipt.setStatus(saved.getStatus());
              receipt.setAttemptCount(saved.getAttemptCount());
              receipt.setLastErrorCode(saved.getLastErrorCode());
              receipt.setLastErrorMessage(saved.getLastErrorMessage());
              receipt.setReceivedAt(saved.getReceivedAt());
              receipt.setProcessedAt(saved.getProcessedAt());
              return receipt;
            });
    when(inboxEventRepository.findById(receipt.getId())).thenReturn(Optional.of(receipt));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-2")).thenReturn(Optional.empty());
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId("evt-200")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    int ingested =
        provider.ingestPushedEvents(
            java.util.List.of(
                pushedLoginEvent(),
                new KeycloakUserEventRepresentation(
                    "evt-201",
                    FIXED_NOW.toEpochMilli(),
                    "REGISTER",
                    "aspen",
                    "c",
                    "kc-sub-2",
                    "s",
                    "ip",
                    null,
                    null)));

    assertThat(ingested).isEqualTo(1);
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(provider.ingestPushedEvents(java.util.List.of())).isZero();
    assertThat(provider.ingestPushedEvents(null)).isZero();
  }

  private KeycloakUserEventRepresentation pushedLoginEvent() {
    return new KeycloakUserEventRepresentation(
        "evt-200",
        FIXED_NOW.toEpochMilli(),
        "LOGIN",
        "aspen",
        "aspen-frontend",
        "kc-sub-2",
        "kc-sess-2",
        "127.0.0.1",
        null,
        null);
  }

  @Test
  void shouldPaginateEventWindowAndPersistCompleteCheckpoint() {
    // ASP-ID-INC-10-011/012/013 : pagination complète (page pleine puis page courte) +
    // checkpoint durable scanComplete=true après ingestion.
    when(keycloakAdminService.listUserEvents(any(), any(), eq(0), eq(200)))
        .thenReturn(ignoredEvents(200, "evt-p0-"));
    when(keycloakAdminService.listUserEvents(any(), any(), eq(200), eq(200)))
        .thenReturn(ignoredEvents(5, "evt-p1-"));
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(0), eq(200))).thenReturn(List.of());
    when(sessionPollCheckpointRepository.findByCheckpointKey("KEYCLOAK_EVENTS"))
        .thenReturn(Optional.empty());

    int ingested = provider.ingestEventWindow();

    assertThat(ingested).isZero();
    InOrder order = inOrder(keycloakAdminService);
    order.verify(keycloakAdminService).listUserEvents(any(), any(), eq(0), eq(200));
    order.verify(keycloakAdminService).listUserEvents(any(), any(), eq(200), eq(200));
    order.verify(keycloakAdminService).listAdminEvents(any(), any(), eq(0), eq(200));
    order.verifyNoMoreInteractions();

    ArgumentCaptor<SessionPollCheckpoint> captor =
        ArgumentCaptor.forClass(SessionPollCheckpoint.class);
    verify(sessionPollCheckpointRepository).save(captor.capture());
    SessionPollCheckpoint checkpoint = captor.getValue();
    assertThat(checkpoint.getCheckpointKey()).isEqualTo("KEYCLOAK_EVENTS");
    LocalDate fixedToday = LocalDate.ofInstant(FIXED_NOW, ZoneOffset.UTC);
    assertThat(checkpoint.getWindowFrom()).isEqualTo(fixedToday.minusDays(1));
    assertThat(checkpoint.getWindowTo()).isEqualTo(fixedToday);
    assertThat(checkpoint.getEventsSeen()).isEqualTo(205);
    assertThat(checkpoint.isScanComplete()).isTrue();
    assertThat(checkpoint.getMaxEventTime()).isEqualTo(FIXED_NOW);
  }

  @Test
  void shouldMarkCheckpointIncompleteWhenPageCapIsReached() {
    // ASP-ID-INC-10-013 : plafond de pages atteint sur une page pleine → scanComplete=false,
    // la fenêtre sera rebalayée au prochain poll (dédup absorbe les relectures).
    SessionSyncServiceProvider cappedProvider =
        new SessionSyncServiceProvider(
            keycloakAdminService,
            userIdentityService,
            userSessionRepository,
            sessionEventRepository,
            inboxEventRepository,
            sessionPollCheckpointRepository,
            sessionServiceProvider,
            new AspenSessionProperties(
                Duration.ofDays(90),
                Duration.ofMinutes(60),
                Duration.ofMinutes(1),
                false,
                false,
                1,
                1,
                Duration.ofSeconds(30),
                100,
                Duration.ofMinutes(1),
                Duration.ofHours(1),
                20,
                Duration.ofSeconds(90)),
            txTemplate,
            mock(JdbcTemplate.class),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            new fr.ece.identity_service.session.services.KeycloakEventNormalizer(
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)),
            new InboxEventMapperImpl(),
            auditService,
            meterRegistry);

    when(keycloakAdminService.listUserEvents(any(), any(), eq(0), eq(200)))
        .thenReturn(ignoredEvents(200, "evt-cap-"));
    when(sessionPollCheckpointRepository.findByCheckpointKey("KEYCLOAK_EVENTS"))
        .thenReturn(Optional.empty());

    int ingested = cappedProvider.ingestEventWindow();

    assertThat(ingested).isZero();
    verify(keycloakAdminService, times(1)).listUserEvents(any(), any(), eq(0), eq(200));
    ArgumentCaptor<SessionPollCheckpoint> captor =
        ArgumentCaptor.forClass(SessionPollCheckpoint.class);
    verify(sessionPollCheckpointRepository).save(captor.capture());
    assertThat(captor.getValue().isScanComplete()).isFalse();
    assertThat(captor.getValue().getEventsSeen()).isEqualTo(200);
  }

  @Test
  void shouldPersistCheckpointOnlyAfterEventsAreProcessed() {
    // RG-ID-INC-10-010 : le checkpoint est écrit après session_event (acquittement), jamais avant.
    UUID identityId = UUID.randomUUID();
    InboxEvent receipt = newReceipt();
    receipt.setDedupKey("evt-300");
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-3"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(inboxEventRepository.findByDedupKey("evt-300"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of(receipt));
    when(inboxEventRepository.save(any(InboxEvent.class)))
        .thenAnswer(
            inv -> {
              InboxEvent saved = inv.getArgument(0);
              receipt.setStatus(saved.getStatus());
              receipt.setAttemptCount(saved.getAttemptCount());
              receipt.setLastErrorCode(saved.getLastErrorCode());
              receipt.setLastErrorMessage(saved.getLastErrorMessage());
              receipt.setReceivedAt(saved.getReceivedAt());
              receipt.setProcessedAt(saved.getProcessedAt());
              return receipt;
            });
    when(inboxEventRepository.findById(receipt.getId())).thenReturn(Optional.of(receipt));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-3")).thenReturn(Optional.empty());
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId("evt-300")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(keycloakAdminService.listUserEvents(any(), any(), eq(0), eq(200)))
        .thenReturn(List.of(pushedLoginEvent300()));
    when(sessionPollCheckpointRepository.findByCheckpointKey("KEYCLOAK_EVENTS"))
        .thenReturn(Optional.empty());

    int ingested = provider.ingestEventWindow();

    assertThat(ingested).isEqualTo(1);
    InOrder order = inOrder(sessionEventRepository, sessionPollCheckpointRepository);
    order.verify(sessionEventRepository).existsByExternalEventId("evt-300");
    order.verify(sessionEventRepository).saveAndFlush(any(SessionEvent.class));
    order.verify(sessionPollCheckpointRepository).findByCheckpointKey("KEYCLOAK_EVENTS");
    order.verify(sessionPollCheckpointRepository).save(any(SessionPollCheckpoint.class));
  }

  @Test
  void shouldIgnoreStaleEventAndTraceDocumentedReason() {
    // ASP-ID-INC-10-014 / RG-ID-INC-10-008/014 / CA-ID-INC-10-008 : un événement plus ancien que
    // le watermark last_event_at n'écrase pas la projection mais reste tracé avec motif
    // STALE_EVENT.
    UUID identityId = UUID.randomUUID();
    Instant watermark = FIXED_NOW.minusSeconds(3600);
    UserSession existing =
        UserSession.builder()
            .id(UUID.randomUUID())
            .keycloakSessionId("kc-sess-stale")
            .userIdentityId(identityId)
            .startedAt(watermark.minusSeconds(7200))
            .status(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE)
            .lastSeenAt(watermark)
            .lastEventAt(watermark)
            .createdAt(watermark)
            .updatedAt(watermark)
            .build();
    InboxEvent receipt = newReceipt("evt-stale");
    stubInboxReceipt(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-stale"))
        .thenReturn(Optional.of(existing));
    when(sessionEventRepository.existsByExternalEventId("evt-stale")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested =
        provider.ingestSingleEvent(
            kcEvent(
                "evt-stale",
                watermark.minusSeconds(60).toEpochMilli(),
                "LOGIN",
                "kc-sub-1",
                "kc-sess-stale"));

    assertThat(ingested).isTrue();
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    verify(userSessionRepository, never()).saveAndFlush(any());
    assertThat(existing.getStatus())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE);
    assertThat(existing.getLastEventAt()).isEqualTo(watermark);

    ArgumentCaptor<SessionEvent> eventCaptor = ArgumentCaptor.forClass(SessionEvent.class);
    verify(sessionEventRepository).saveAndFlush(eventCaptor.capture());
    assertThat(eventCaptor.getValue().getMetadata())
        .containsEntry("applied", false)
        .containsEntry("ignoreReason", "STALE_EVENT");
  }

  @Test
  void shouldNotRevokeSessionOnStaleRevokeEvent() {
    // RG-ID-INC-10-008 : un LOGOUT/REMOVE_SESSION obsolète ne doit pas révoquer une session
    // dont le watermark est plus récent.
    UUID identityId = UUID.randomUUID();
    Instant watermark = FIXED_NOW.minusSeconds(1800);
    UserSession existing =
        UserSession.builder()
            .id(UUID.randomUUID())
            .keycloakSessionId("kc-sess-stale-revoke")
            .userIdentityId(identityId)
            .startedAt(watermark.minusSeconds(7200))
            .status(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE)
            .lastSeenAt(watermark)
            .lastEventAt(watermark)
            .createdAt(watermark)
            .updatedAt(watermark)
            .build();
    InboxEvent receipt = newReceipt("evt-stale-revoke");
    stubInboxReceipt(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-stale-revoke"))
        .thenReturn(Optional.of(existing));
    when(sessionEventRepository.existsByExternalEventId("evt-stale-revoke")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested =
        provider.ingestSingleEvent(
            kcEvent(
                "evt-stale-revoke",
                watermark.minusSeconds(30).toEpochMilli(),
                "REMOVE_SESSION",
                "kc-sub-1",
                "kc-sess-stale-revoke"));

    assertThat(ingested).isTrue();
    verify(userSessionRepository, never()).saveAndFlush(any());
    assertThat(existing.getStatus())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE);
    assertThat(existing.getEndedAt()).isNull();
  }

  @Test
  void shouldApplyNewerEventAndAdvanceWatermark() {
    // ASP-ID-INC-10-014 : un événement postérieur au watermark est appliqué et avance
    // last_event_at.
    UUID identityId = UUID.randomUUID();
    Instant watermark = FIXED_NOW.minusSeconds(3600);
    Instant newer = FIXED_NOW.minusSeconds(60);
    UserSession existing =
        UserSession.builder()
            .id(UUID.randomUUID())
            .keycloakSessionId("kc-sess-newer")
            .userIdentityId(identityId)
            .startedAt(watermark.minusSeconds(7200))
            .status(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE)
            .lastSeenAt(watermark)
            .lastEventAt(watermark)
            .createdAt(watermark)
            .updatedAt(watermark)
            .build();
    InboxEvent receipt = newReceipt("evt-newer");
    stubInboxReceipt(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-newer"))
        .thenReturn(Optional.of(existing));
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(sessionEventRepository.existsByExternalEventId("evt-newer")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested =
        provider.ingestSingleEvent(
            kcEvent("evt-newer", newer.toEpochMilli(), "LOGIN", "kc-sub-1", "kc-sess-newer"));

    assertThat(ingested).isTrue();
    ArgumentCaptor<UserSession> sessionCaptor = ArgumentCaptor.forClass(UserSession.class);
    verify(userSessionRepository).saveAndFlush(sessionCaptor.capture());
    UserSession applied = sessionCaptor.getValue();
    assertThat(applied.getStatus())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE);
    assertThat(applied.getLastEventAt()).isEqualTo(newer);
    assertThat(applied.getLastSeenAt()).isEqualTo(newer);

    ArgumentCaptor<SessionEvent> eventCaptor = ArgumentCaptor.forClass(SessionEvent.class);
    verify(sessionEventRepository).saveAndFlush(eventCaptor.capture());
    assertThat(eventCaptor.getValue().getMetadata()).doesNotContainKey("ignoreReason");
  }

  @Test
  void shouldProcessOutOfOrderBatchInOccurredAtOrder() {
    // ASP-ID-INC-10-014 / RG-ID-INC-10-007 : un lot SPI désordonné est trié par occurredAt —
    // LOGIN@T1 puis LOGOUT@T2 ⇒ session TERMINATED (fin naturelle, ASP-ID-INC-12-005). Sans
    // tri, le LOGOUT arriverait sur une session inexistante (ignoré) et le LOGIN final
    // laisserait ACTIVE.
    UUID identityId = UUID.randomUUID();
    Instant loginAt = FIXED_NOW.minusSeconds(120);
    Instant logoutAt = FIXED_NOW.minusSeconds(30);
    java.util.concurrent.atomic.AtomicReference<UserSession> stored =
        new java.util.concurrent.atomic.AtomicReference<>();
    InboxEvent receiptLogin = newReceipt("evt-oo-login");
    InboxEvent receiptLogout = newReceipt("evt-oo-logout");
    stubInboxReceipts(receiptLogin, receiptLogout);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-oo"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-oo"))
        .thenAnswer(inv -> Optional.ofNullable(stored.get()));
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              stored.set(s);
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId(any())).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    int ingested =
        provider.ingestPushedEvents(
            List.of(
                kcEvent(
                    "evt-oo-logout", logoutAt.toEpochMilli(), "LOGOUT", "kc-sub-oo", "kc-sess-oo"),
                kcEvent(
                    "evt-oo-login", loginAt.toEpochMilli(), "LOGIN", "kc-sub-oo", "kc-sess-oo")));

    assertThat(ingested).isEqualTo(2);
    assertThat(stored.get()).isNotNull();
    assertThat(stored.get().getStatus())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.TERMINATED);
    assertThat(stored.get().getEndedAt()).isEqualTo(logoutAt);
    assertThat(stored.get().getLastEventAt()).isEqualTo(logoutAt);
    assertThat(receiptLogin.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(receiptLogout.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
  }

  @Test
  void shouldDistinguishRevokedFromTerminatedSession() {
    // ASP-ID-INC-12-005 : REMOVE_SESSION (révocation) ⇒ REVOKED, distinct du LOGOUT ⇒
    // TERMINATED vérifié par shouldProcessOutOfOrderBatchInOccurredAtOrder.
    UUID identityId = UUID.randomUUID();
    Instant startedAt = FIXED_NOW.minusSeconds(3600);
    UserSession existing =
        UserSession.builder()
            .id(UUID.randomUUID())
            .keycloakSessionId("kc-sess-revoked")
            .userIdentityId(identityId)
            .startedAt(startedAt)
            .status(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE)
            .lastSeenAt(startedAt)
            .lastEventAt(startedAt)
            .createdAt(startedAt)
            .updatedAt(startedAt)
            .build();
    InboxEvent receipt = newReceipt("evt-revoke-native");
    stubInboxReceipt(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-revoked"))
        .thenReturn(Optional.of(existing));
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    when(sessionEventRepository.existsByExternalEventId("evt-revoke-native")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested =
        provider.ingestSingleEvent(
            kcEvent(
                "evt-revoke-native",
                FIXED_NOW.minusSeconds(60).toEpochMilli(),
                "REMOVE_SESSION",
                "kc-sub-1",
                "kc-sess-revoked"));

    assertThat(ingested).isTrue();
    assertThat(existing.getStatus())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.REVOKED);
    assertThat(existing.getEndedAt()).isEqualTo(FIXED_NOW.minusSeconds(60));
  }

  @Test
  void shouldSubstituteReceiptTimeWhenOccurredAtMissing() {
    // occurredAt absent (time null) : le normaliseur substitue l'horloge de réception — l'événement
    // est appliqué avec occurredAt = FIXED_NOW, jamais de watermark nul.
    UUID identityId = UUID.randomUUID();
    java.util.concurrent.atomic.AtomicReference<UserSession> stored =
        new java.util.concurrent.atomic.AtomicReference<>();
    InboxEvent receipt = newReceipt("evt-no-time");
    stubInboxReceipt(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-no-time"))
        .thenAnswer(inv -> Optional.ofNullable(stored.get()));
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              stored.set(s);
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId("evt-no-time")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested =
        provider.ingestSingleEvent(
            new KeycloakUserEventRepresentation(
                "evt-no-time",
                null,
                "LOGIN",
                "aspen",
                "aspen-frontend",
                "kc-sub-1",
                "kc-sess-no-time",
                "127.0.0.1",
                null,
                null));

    assertThat(ingested).isTrue();
    assertThat(stored.get()).isNotNull();
    assertThat(stored.get().getLastEventAt()).isEqualTo(FIXED_NOW);
    ArgumentCaptor<SessionEvent> eventCaptor = ArgumentCaptor.forClass(SessionEvent.class);
    verify(sessionEventRepository).saveAndFlush(eventCaptor.capture());
    assertThat(eventCaptor.getValue().getOccurredAt()).isEqualTo(FIXED_NOW);
  }

  @Test
  void shouldRetryFailedInboxEventFromPersistedPayload() {
    // ASP-ID-INC-10-016 / RG-ID-INC-10-013 : rejeu administrateur d'un FAILED depuis le snapshot
    // payload (V15) — même pipeline que l'ingestion, sans appel Keycloak, audité.
    UUID identityId = UUID.randomUUID();
    InboxEvent receipt = newReceipt("evt-retry-1");
    receipt.setStatus(InboxEventStatus.FAILED);
    receipt.setAttemptCount(1);
    receipt.setLastErrorCode("UNKNOWN_IDENTITY");
    receipt.setPayload(retryPayload());
    when(inboxEventRepository.findByIdForUpdateSkipLocked(receipt.getId()))
        .thenReturn(Optional.of(receipt));
    when(inboxEventRepository.findById(receipt.getId())).thenReturn(Optional.of(receipt));
    when(inboxEventRepository.save(any(InboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-retry"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-retry"))
        .thenReturn(Optional.empty());
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId("evt-retry-1")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    var response = provider.retryInboxEvent(receipt.getId(), "admin-sub", "trace-1");

    assertThat(response.status()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(receipt.getAttemptCount()).isEqualTo(2);
    assertThat(receipt.getLastErrorCode()).isNull();
    verify(sessionEventRepository).saveAndFlush(any(SessionEvent.class));
    verify(auditService).recordSuccess(any(AuditRecordCommand.class));
    var counter =
        meterRegistry
            .find("aspen.session.events")
            .tags("outcome", "processed", "type", "LOGIN")
            .counter();
    assertThat(counter).isNotNull();
    assertThat(counter.count()).isEqualTo(1);
  }

  @Test
  void shouldRejectRetryWhenContractVersionIsIncompatible() {
    // INC-18-050 : un snapshot d'un contrat majeur incompatible n'est pas rejouable.
    InboxEvent receipt = newReceipt("evt-retry-v2");
    receipt.setStatus(InboxEventStatus.FAILED);
    receipt.setAttemptCount(1);
    java.util.Map<String, Object> payload = retryPayload();
    payload.put("contractVersion", "evenements-keycloak-v2.0");
    receipt.setPayload(payload);
    when(inboxEventRepository.findByIdForUpdateSkipLocked(receipt.getId()))
        .thenReturn(Optional.of(receipt));

    assertThatThrownBy(() -> provider.retryInboxEvent(receipt.getId(), "admin-sub", "trace-1"))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("not replayable");
    verify(sessionEventRepository, never()).saveAndFlush(any(SessionEvent.class));
  }

  @Test
  void shouldRejectRetryWhenInboxEventIsNotFailed() {
    // RG-ID-INC-10-013 : seul un FAILED est rejouable — RECEIVED/PROCESSED ⇒ 409.
    InboxEvent receipt = newReceipt("evt-not-failed");
    receipt.setStatus(InboxEventStatus.RECEIVED);
    when(inboxEventRepository.findByIdForUpdateSkipLocked(receipt.getId()))
        .thenReturn(Optional.of(receipt));

    assertThatThrownBy(() -> provider.retryInboxEvent(receipt.getId(), "admin-sub", "trace-1"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    verify(sessionEventRepository, never()).saveAndFlush(any());
    verify(auditService, never()).recordSuccess(any());
  }

  @Test
  void shouldRejectRetryWhenPayloadIsMissing() {
    // Lignes antérieures à V15 (payload null) : consultables mais non rejouables ⇒ 409.
    InboxEvent receipt = newReceipt("evt-no-payload");
    receipt.setStatus(InboxEventStatus.FAILED);
    when(inboxEventRepository.findByIdForUpdateSkipLocked(receipt.getId()))
        .thenReturn(Optional.of(receipt));

    assertThatThrownBy(() -> provider.retryInboxEvent(receipt.getId(), "admin-sub", "trace-1"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    verify(sessionEventRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldReturnNotFoundWhenRetryingUnknownInboxEvent() {
    UUID unknownId = UUID.randomUUID();
    when(inboxEventRepository.findByIdForUpdateSkipLocked(unknownId)).thenReturn(Optional.empty());
    when(inboxEventRepository.existsById(unknownId)).thenReturn(false);

    assertThatThrownBy(() -> provider.retryInboxEvent(unknownId, "admin-sub", "trace-1"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
  }

  @Test
  void shouldSearchInboxEventsWithBoundedPageAndStatusFilter() {
    // RG-ID-INC-10-013 : consultation paginée bornée des événements en échec.
    InboxEvent failed = newReceipt("evt-search-1");
    failed.setStatus(InboxEventStatus.FAILED);
    when(inboxEventRepository.findAll(any(Specification.class), any(PageRequest.class)))
        .thenReturn(new PageImpl<>(List.of(failed), PageRequest.of(0, 100), 1));

    var page = provider.searchInboxEvents("FAILED", null, null, 0, 500, "createdAt,desc");

    assertThat(page.content()).hasSize(1);
    assertThat(page.content().get(0).dedupKey()).isEqualTo("evt-search-1");
    assertThat(page.content().get(0).status()).isEqualTo(InboxEventStatus.FAILED);
    // taille bornée côté serveur : size=500 demandée ⇒ PageRequest plafonné à 100
    ArgumentCaptor<PageRequest> pageCaptor = ArgumentCaptor.forClass(PageRequest.class);
    verify(inboxEventRepository).findAll(any(Specification.class), pageCaptor.capture());
    assertThat(pageCaptor.getValue().getPageSize()).isEqualTo(100);
  }

  @Test
  void shouldRejectUnsupportedInboxSortField() {
    assertThatThrownBy(() -> provider.searchInboxEvents(null, null, null, 0, 20, "dedupKey,asc"))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.VALIDATION_ERROR);
  }

  @Test
  void shouldDrainDueFailedInboxEventFromPayload() {
    // ASP-ID-INC-10-009/010 : worker dédié — FAILED échu (backoff passé) reclammé, attempt_count
    // incrémenté, snapshot payload rejoué sans appel Keycloak, PROCESSED.
    UUID identityId = UUID.randomUUID();
    InboxEvent receipt = newReceipt("evt-worker-1");
    receipt.setStatus(InboxEventStatus.FAILED);
    receipt.setAttemptCount(1);
    receipt.setNextAttemptAt(FIXED_NOW.minusSeconds(60));
    receipt.setPayload(retryPayload());
    stubWorkerClaim(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-retry"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByKeycloakSessionId("kc-sess-retry"))
        .thenReturn(Optional.empty());
    when(userSessionRepository.saveAndFlush(any(UserSession.class)))
        .thenAnswer(
            inv -> {
              UserSession s = inv.getArgument(0);
              s.setId(UUID.randomUUID());
              return s;
            });
    when(sessionEventRepository.existsByExternalEventId("evt-worker-1")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    int processed = provider.drainDueInboxEvents(FIXED_NOW);

    assertThat(processed).isEqualTo(1);
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.PROCESSED);
    assertThat(receipt.getAttemptCount()).isEqualTo(2);
    assertThat(receipt.getNextAttemptAt()).isNull();
    verify(sessionEventRepository).saveAndFlush(any(SessionEvent.class));
  }

  @Test
  void shouldApplyExponentialBackoffWhenWorkerRetryFails() {
    // ASP-ID-INC-10-010 : échec ⇒ FAILED + next_attempt_at = now + base*2^(attempts-1).
    // attempt_count 1 → claim 2 → backoff 1min*2^1 = 2min.
    InboxEvent receipt = newReceipt("evt-worker-2");
    receipt.setStatus(InboxEventStatus.FAILED);
    receipt.setAttemptCount(1);
    receipt.setNextAttemptAt(FIXED_NOW.minusSeconds(60));
    receipt.setPayload(retryPayload());
    stubWorkerClaim(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-retry"))
        .thenReturn(Optional.empty());

    int processed = provider.drainDueInboxEvents(FIXED_NOW);

    assertThat(processed).isZero();
    assertThat(receipt.getStatus()).isEqualTo(InboxEventStatus.FAILED);
    assertThat(receipt.getNextAttemptAt()).isEqualTo(FIXED_NOW.plus(Duration.ofMinutes(2)));
    assertThat(receipt.getLastErrorCode()).isEqualTo("UNKNOWN_IDENTITY");
  }

  @Test
  void shouldCapBackoffAtConfiguredMaximum() {
    // attempt_count 15 → claim 16 → backoff plafonné à inbox-backoff-max (1h).
    InboxEvent receipt = newReceipt("evt-worker-3");
    receipt.setStatus(InboxEventStatus.FAILED);
    receipt.setAttemptCount(15);
    receipt.setNextAttemptAt(FIXED_NOW.minusSeconds(60));
    receipt.setPayload(retryPayload());
    stubWorkerClaim(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-retry"))
        .thenReturn(Optional.empty());

    provider.drainDueInboxEvents(FIXED_NOW);

    assertThat(receipt.getNextAttemptAt()).isEqualTo(FIXED_NOW.plus(Duration.ofHours(1)));
  }

  @Test
  void shouldSkipWorkerClaimWhenEventIsNotEligible() {
    // Backoff non échu / statut PROCESSED / payload absent ⇒ le claim retourne null, rien traité.
    InboxEvent future = newReceipt("evt-worker-4");
    future.setStatus(InboxEventStatus.FAILED);
    future.setAttemptCount(1);
    future.setNextAttemptAt(FIXED_NOW.plus(Duration.ofMinutes(30)));
    future.setPayload(retryPayload());
    InboxEvent noPayload = newReceipt("evt-worker-5");
    noPayload.setStatus(InboxEventStatus.RECEIVED);
    noPayload.setPayload(null);
    when(inboxEventRepository.findDueIdsForUpdateSkipLocked(eq(FIXED_NOW), eq(100), eq(20)))
        .thenReturn(List.of(future.getId(), noPayload.getId()));
    when(inboxEventRepository.findByIdForUpdateSkipLocked(future.getId()))
        .thenReturn(Optional.of(future));
    when(inboxEventRepository.findByIdForUpdateSkipLocked(noPayload.getId()))
        .thenReturn(Optional.of(noPayload));
    when(inboxEventRepository.save(any(InboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));

    int processed = provider.drainDueInboxEvents(FIXED_NOW);

    assertThat(processed).isZero();
    assertThat(future.getAttemptCount()).isEqualTo(1);
    assertThat(future.getNextAttemptAt()).isEqualTo(FIXED_NOW.plus(Duration.ofMinutes(30)));
    verify(userIdentityService, never()).findAccountViewByKeycloakSubject(any());
  }

  private void stubWorkerClaim(InboxEvent receipt) {
    when(inboxEventRepository.findDueIdsForUpdateSkipLocked(eq(FIXED_NOW), eq(100), eq(20)))
        .thenReturn(List.of(receipt.getId()));
    when(inboxEventRepository.findByIdForUpdateSkipLocked(receipt.getId()))
        .thenReturn(Optional.of(receipt));
    when(inboxEventRepository.findById(receipt.getId())).thenReturn(Optional.of(receipt));
    when(inboxEventRepository.save(any(InboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
  }

  @Test
  void shouldRevokeAllActiveSessionsOnCredentialUpdate() {
    // INC-14-017 (WP-ID-040, DEC-IMPL-45) : UPDATE_PASSWORD révoque TOUTES les sessions ACTIVE
    // de l'utilisateur, y compris celle portée par l'événement ; les sessions déjà terminées
    // ne sont pas touchées ; session_event porte session_id NULL + type CREDENTIAL_UPDATED.
    UUID identityId = UUID.randomUUID();
    Instant startedAt = FIXED_NOW.minusSeconds(3600);
    Instant occurredAt = FIXED_NOW.minusSeconds(30);
    UserSession activeA = activeSession(identityId, "kc-sess-a", startedAt);
    UserSession activeB = activeSession(identityId, "kc-sess-b", startedAt);
    UserSession terminated = activeSession(identityId, "kc-sess-old", startedAt);
    terminated.setStatus(fr.ece.identity_service.session.entities.SessionStatus.TERMINATED);
    terminated.setEndedAt(startedAt.plusSeconds(60));

    InboxEvent receipt = newReceipt("evt-pwd-change");
    stubInboxReceipt(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByUserIdentityIdAndStatusIn(
            eq(identityId),
            eq(List.of(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE))))
        .thenReturn(List.of(activeA, activeB));
    when(userSessionRepository.save(any(UserSession.class))).thenAnswer(inv -> inv.getArgument(0));
    when(sessionEventRepository.existsByExternalEventId("evt-pwd-change")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested =
        provider.ingestSingleEvent(
            kcEvent(
                "evt-pwd-change",
                occurredAt.toEpochMilli(),
                "UPDATE_PASSWORD",
                "kc-sub-1",
                "kc-sess-a"));

    assertThat(ingested).isTrue();
    for (UserSession session : List.of(activeA, activeB)) {
      assertThat(session.getStatus())
          .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.REVOKED);
      assertThat(session.getEndedAt()).isEqualTo(occurredAt);
      assertThat(session.getLastEventAt()).isEqualTo(occurredAt);
    }
    assertThat(terminated.getStatus())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.TERMINATED);
    verify(userSessionRepository, never()).findByKeycloakSessionId(any());

    org.mockito.ArgumentCaptor<SessionEvent> eventCaptor =
        org.mockito.ArgumentCaptor.forClass(SessionEvent.class);
    verify(sessionEventRepository).saveAndFlush(eventCaptor.capture());
    SessionEvent persisted = eventCaptor.getValue();
    assertThat(persisted.getEventType())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionEventType.CREDENTIAL_UPDATED);
    assertThat(persisted.getSessionId()).isNull();
    assertThat(persisted.getUserIdentityId()).isEqualTo(identityId);
  }

  @Test
  void shouldNotRevokeNewerSessionOnStaleCredentialUpdate() {
    // Watermark last_event_at : un UPDATE_PASSWORD plus ancien que le dernier événement appliqué
    // d'une session ne la révoque pas (même règle STALE_EVENT que les événements unitaire).
    UUID identityId = UUID.randomUUID();
    Instant startedAt = FIXED_NOW.minusSeconds(3600);
    UserSession fresh = activeSession(identityId, "kc-sess-fresh", startedAt);
    fresh.setLastEventAt(FIXED_NOW); // postérieur à l'UPDATE_PASSWORD (FIXED_NOW - 60)

    InboxEvent receipt = newReceipt("evt-pwd-stale");
    stubInboxReceipt(receipt);
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(userSessionRepository.findByUserIdentityIdAndStatusIn(
            eq(identityId),
            eq(List.of(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE))))
        .thenReturn(List.of(fresh));
    when(sessionEventRepository.existsByExternalEventId("evt-pwd-stale")).thenReturn(false);
    when(sessionEventRepository.saveAndFlush(any(SessionEvent.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean ingested =
        provider.ingestSingleEvent(
            kcEvent(
                "evt-pwd-stale",
                FIXED_NOW.minusSeconds(60).toEpochMilli(),
                "UPDATE_PASSWORD",
                "kc-sub-1",
                "kc-sess-fresh"));

    assertThat(ingested).isTrue();
    assertThat(fresh.getStatus())
        .isEqualTo(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE);
    verify(userSessionRepository, never()).save(any(UserSession.class));
  }

  private static UserSession activeSession(UUID identityId, String kcSessionId, Instant at) {
    return UserSession.builder()
        .id(UUID.randomUUID())
        .keycloakSessionId(kcSessionId)
        .userIdentityId(identityId)
        .startedAt(at)
        .status(fr.ece.identity_service.session.entities.SessionStatus.ACTIVE)
        .lastSeenAt(at)
        .lastEventAt(at)
        .createdAt(at)
        .updatedAt(at)
        .build();
  }

  private static java.util.Map<String, Object> retryPayload() {
    java.util.Map<String, Object> payload = new java.util.HashMap<>();
    payload.put("rawType", "LOGIN");
    payload.put("type", "LOGIN");
    payload.put("userId", "kc-sub-retry");
    payload.put("sessionId", "kc-sess-retry");
    payload.put("clientId", "aspen-frontend");
    payload.put("occurredAt", FIXED_NOW.minusSeconds(300).toString());
    payload.put("ipAddress", "127.0.0.1");
    payload.put("userAgent", "test-agent");
    payload.put("result", "SUCCESS");
    payload.put("metadata", java.util.Map.of("clientId", "aspen-frontend"));
    return payload;
  }

  private static KeycloakUserEventRepresentation kcEvent(
      String id, Long time, String type, String userId, String sessionId) {
    return new KeycloakUserEventRepresentation(
        id, time, type, "aspen", "aspen-frontend", userId, sessionId, "127.0.0.1", null, null);
  }

  private void stubInboxReceipt(InboxEvent receipt) {
    stubInboxReceipts(receipt);
  }

  private void stubInboxReceipts(InboxEvent... receipts) {
    java.util.Map<UUID, InboxEvent> byId = new java.util.HashMap<>();
    for (InboxEvent receipt : receipts) {
      byId.put(receipt.getId(), receipt);
      when(inboxEventRepository.findByDedupKey(receipt.getDedupKey())).thenReturn(Optional.empty());
    }
    when(inboxEventRepository.save(any(InboxEvent.class)))
        .thenAnswer(
            inv -> {
              InboxEvent saved = inv.getArgument(0);
              InboxEvent target = byId.get(saved.getId());
              if (target == null) {
                for (InboxEvent candidate : byId.values()) {
                  if (candidate.getDedupKey().equals(saved.getDedupKey())) {
                    target = candidate;
                    break;
                  }
                }
              }
              InboxEvent sink = target != null ? target : saved;
              sink.setStatus(saved.getStatus());
              sink.setAttemptCount(saved.getAttemptCount());
              sink.setLastErrorCode(saved.getLastErrorCode());
              sink.setLastErrorMessage(saved.getLastErrorMessage());
              sink.setReceivedAt(saved.getReceivedAt());
              sink.setProcessedAt(saved.getProcessedAt());
              return sink;
            });
    when(inboxEventRepository.findById(any(UUID.class)))
        .thenAnswer(inv -> Optional.ofNullable(byId.get(inv.getArgument(0))));
  }

  private InboxEvent newReceipt(String dedupKey) {
    return InboxEvent.builder()
        .id(UUID.randomUUID())
        .dedupKey(dedupKey)
        .status(InboxEventStatus.RECEIVED)
        .attemptCount(0)
        .receivedAt(FIXED_NOW)
        .createdAt(FIXED_NOW)
        .updatedAt(FIXED_NOW)
        .build();
  }

  private static List<KeycloakUserEventRepresentation> ignoredEvents(int count, String idPrefix) {
    return java.util.stream.IntStream.range(0, count)
        .mapToObj(
            i ->
                new KeycloakUserEventRepresentation(
                    idPrefix + i,
                    FIXED_NOW.toEpochMilli(),
                    "REGISTER",
                    "aspen",
                    "c",
                    "kc-sub-x",
                    "s" + i,
                    "ip",
                    null,
                    null))
        .toList();
  }

  @Test
  void shouldRevokeAllSessionsOnAdminLogoutEvent() {
    UUID identityId = UUID.randomUUID();
    when(keycloakAdminService.listUserEvents(any(), any(), eq(0), eq(200))).thenReturn(List.of());
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(0), eq(200)))
        .thenReturn(
            List.of(
                new KeycloakAdminEventRepresentation(
                    "adm-1",
                    FIXED_NOW.toEpochMilli(),
                    "ACTION",
                    "USER",
                    "users/kc-sub-1/logout",
                    null)));
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(200), eq(200)))
        .thenReturn(List.of());
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));
    when(sessionServiceProvider.revokeSessionsFromAdminEvent(
            eq(identityId), eq(null), any(), eq(null)))
        .thenReturn(2);

    provider.ingestEventWindow();

    verify(sessionServiceProvider)
        .revokeSessionsFromAdminEvent(eq(identityId), eq(null), eq(FIXED_NOW), eq(null));
  }

  @Test
  void shouldRevokeSingleSessionOnAdminSessionDelete() {
    UUID identityId = UUID.randomUUID();
    when(keycloakAdminService.listUserEvents(any(), any(), eq(0), eq(200))).thenReturn(List.of());
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(0), eq(200)))
        .thenReturn(
            List.of(
                new KeycloakAdminEventRepresentation(
                    "adm-2",
                    FIXED_NOW.toEpochMilli(),
                    "DELETE",
                    "USER",
                    "users/kc-sub-1/sessions/kc-sess-9",
                    null)));
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(200), eq(200)))
        .thenReturn(List.of());
    when(userIdentityService.findAccountViewByKeycloakSubject("kc-sub-1"))
        .thenReturn(Optional.of(accountView(identityId)));

    provider.ingestEventWindow();

    verify(sessionServiceProvider)
        .revokeSessionsFromAdminEvent(eq(identityId), eq("kc-sess-9"), eq(FIXED_NOW), eq(null));
  }

  @Test
  void shouldIgnoreNonRevocationAdminEvents() {
    when(keycloakAdminService.listUserEvents(any(), any(), eq(0), eq(200))).thenReturn(List.of());
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(0), eq(200)))
        .thenReturn(
            List.of(
                new KeycloakAdminEventRepresentation(
                    "adm-3", FIXED_NOW.toEpochMilli(), "UPDATE", "USER", "users/kc-sub-1", null)));
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(200), eq(200)))
        .thenReturn(List.of());

    provider.ingestEventWindow();

    verify(sessionServiceProvider, never())
        .revokeSessionsFromAdminEvent(any(), any(), any(), any());
    verify(userIdentityService, never()).findAccountViewByKeycloakSubject(any());
  }

  @Test
  void shouldIgnoreAdminRevocationForUnknownIdentity() {
    when(keycloakAdminService.listUserEvents(any(), any(), eq(0), eq(200))).thenReturn(List.of());
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(0), eq(200)))
        .thenReturn(
            List.of(
                new KeycloakAdminEventRepresentation(
                    "adm-4",
                    FIXED_NOW.toEpochMilli(),
                    "ACTION",
                    "USER",
                    "users/unknown-kc/logout",
                    null)));
    when(keycloakAdminService.listAdminEvents(any(), any(), eq(200), eq(200)))
        .thenReturn(List.of());
    when(userIdentityService.findAccountViewByKeycloakSubject("unknown-kc"))
        .thenReturn(Optional.empty());

    provider.ingestEventWindow();

    verify(sessionServiceProvider, never())
        .revokeSessionsFromAdminEvent(any(), any(), any(), any());
  }

  private static KeycloakUserEventRepresentation pushedLoginEvent300() {
    return new KeycloakUserEventRepresentation(
        "evt-300",
        FIXED_NOW.toEpochMilli(),
        "LOGIN",
        "aspen",
        "aspen-frontend",
        "kc-sub-3",
        "kc-sess-3",
        "127.0.0.1",
        null,
        null);
  }

  private InboxEvent newReceipt() {
    return InboxEvent.builder()
        .id(UUID.randomUUID())
        .dedupKey("evt-100")
        .status(InboxEventStatus.RECEIVED)
        .attemptCount(0)
        .receivedAt(FIXED_NOW)
        .createdAt(FIXED_NOW)
        .updatedAt(FIXED_NOW)
        .build();
  }

  private KeycloakUserEventRepresentation loginEvent() {
    return new KeycloakUserEventRepresentation(
        "evt-100",
        FIXED_NOW.toEpochMilli(),
        "LOGIN",
        "aspen",
        "aspen-frontend",
        "kc-sub-1",
        "kc-sess-1",
        "127.0.0.1",
        null,
        null);
  }

  private UserIdentityAccountView accountView(UUID id) {
    return new UserIdentityAccountView(
        id,
        "kc-sub-1",
        "sync@aspen.dev",
        "sync.user",
        null,
        null,
        true,
        "Sync",
        "User",
        null,
        AccountStatus.ACTIVE,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        null);
  }
}
