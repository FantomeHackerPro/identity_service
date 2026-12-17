package fr.ece.identity_service.session.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.repository.AuditEntryRepository;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.repository.UserContactRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.session.entities.SessionEvent;
import fr.ece.identity_service.session.entities.SessionEventResult;
import fr.ece.identity_service.session.entities.SessionEventSource;
import fr.ece.identity_service.session.entities.SessionEventType;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import fr.ece.identity_service.support.AuditTestCleaner;
import java.net.InetAddress;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class SessionRepositoryIntegrationTest extends AbstractPostgresIntegrationTest {

  @Autowired private UserSessionRepository userSessionRepository;
  @Autowired private SessionEventRepository sessionEventRepository;
  @Autowired private UserIdentityRepository userIdentityRepository;
  @Autowired private UserContactRepository userContactRepository;
  @Autowired private AccountOperationRepository accountOperationRepository;
  @Autowired private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Autowired private AuditEntryRepository auditEntryRepository;
  @Autowired private AuditTestCleaner auditTestCleaner;
  @Autowired private TransactionTemplate transactionTemplate;
  @Autowired private Flyway flyway;

  @BeforeEach
  void cleanDatabase() {
    sessionEventRepository.deleteAll();
    userSessionRepository.deleteAll();
    auditTestCleaner.deleteAll();
    accountOperationRepository.deleteAll();
    accountLifecycleHistoryRepository.deleteAll();
    userContactRepository.deleteAll();
    userIdentityRepository.deleteAll();
  }

  @AfterEach
  void cleanSessionTablesAfter() {
    sessionEventRepository.deleteAll();
    userSessionRepository.deleteAll();
  }

  @Test
  void flywayV6ShouldApplySessionTablesAndSupportInetAndDeduplicationConstraints()
      throws Exception {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().getVersion())
        .contains("1", "2", "3", "4", "5", "6");

    Instant now = Instant.parse("2026-12-06T04:00:00Z");
    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-repo-1")
                .email("session.repo@aspen.dev")
                .username("session.repo")
                .emailVerified(true)
                .firstName("Session")
                .lastName("Repo")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(now)
                .updatedAt(now)
                .build());

    UserSession savedSession =
        userSessionRepository.saveAndFlush(
            UserSession.builder()
                .keycloakSessionId("kc-sid-inet-1")
                .userIdentityId(identity.getId())
                .startedAt(now)
                .lastSeenAt(now)
                .status(SessionStatus.ACTIVE)
                .clientId("aspen-frontend")
                .ipAddress(InetAddress.getByName("2001:db8::1"))
                .userAgent("Mozilla/5.0")
                .createdAt(now)
                .updatedAt(now)
                .build());

    assertThat(savedSession.getIpAddress().getHostAddress()).contains("2001:db8");

    sessionEventRepository.saveAndFlush(
        SessionEvent.builder()
            .sessionId(savedSession.getId())
            .userIdentityId(identity.getId())
            .externalEventId("evt-dedup-1")
            .eventType(SessionEventType.LOGIN)
            .result(SessionEventResult.SUCCESS)
            .occurredAt(now)
            .source(SessionEventSource.KEYCLOAK)
            .ipAddress(InetAddress.getByName("192.168.10.20"))
            .metadata(Map.of("clientId", "aspen-frontend"))
            .build());

    SessionEvent duplicateEvent =
        SessionEvent.builder()
            .sessionId(savedSession.getId())
            .userIdentityId(identity.getId())
            .externalEventId("evt-dedup-1")
            .eventType(SessionEventType.LOGIN)
            .result(SessionEventResult.SUCCESS)
            .occurredAt(now)
            .source(SessionEventSource.KEYCLOAK)
            .build();

    assertThatThrownBy(() -> sessionEventRepository.saveAndFlush(duplicateEvent))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldPurgeOnlyExpiredEventsAndInactiveSessionsOlderThanCutoff() {
    Instant now = Instant.parse("2026-12-06T04:00:00Z");
    Instant old = now.minus(95, ChronoUnit.DAYS);
    Instant cutoff = now.minus(90, ChronoUnit.DAYS);

    UserIdentity identity =
        userIdentityRepository.saveAndFlush(
            UserIdentity.builder()
                .keycloakUserId("kc-purge-1")
                .email("purge@aspen.dev")
                .username("purge")
                .emailVerified(true)
                .firstName("Purge")
                .lastName("User")
                .status(AccountStatus.ACTIVE)
                .accountType(AccountType.STANDARD)
                .createdAt(old)
                .updatedAt(now)
                .build());

    UserSession oldRevoked =
        userSessionRepository.saveAndFlush(
            UserSession.builder()
                .keycloakSessionId("sid-old-revoked")
                .userIdentityId(identity.getId())
                .startedAt(old)
                .endedAt(old)
                .status(SessionStatus.REVOKED)
                .createdAt(old)
                .updatedAt(old)
                .build());
    UserSession activeRecent =
        userSessionRepository.saveAndFlush(
            UserSession.builder()
                .keycloakSessionId("sid-active-recent")
                .userIdentityId(identity.getId())
                .startedAt(now)
                .status(SessionStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build());

    sessionEventRepository.saveAndFlush(
        SessionEvent.builder()
            .sessionId(oldRevoked.getId())
            .userIdentityId(identity.getId())
            .eventType(SessionEventType.LOGIN)
            .result(SessionEventResult.SUCCESS)
            .occurredAt(old)
            .source(SessionEventSource.KEYCLOAK)
            .build());
    sessionEventRepository.saveAndFlush(
        SessionEvent.builder()
            .sessionId(activeRecent.getId())
            .userIdentityId(identity.getId())
            .eventType(SessionEventType.LOGIN)
            .result(SessionEventResult.SUCCESS)
            .occurredAt(now)
            .source(SessionEventSource.KEYCLOAK)
            .build());

    transactionTemplate.executeWithoutResult(
        status -> {
          assertThat(userSessionRepository.tryAdvisoryXactLock(999_001L)).isTrue();
          int deletedEvents = sessionEventRepository.deleteEventsOlderThan(cutoff);
          int deletedSessions = userSessionRepository.deleteInactiveSessionsOlderThan(cutoff);
          assertThat(deletedEvents).isEqualTo(1);
          assertThat(deletedSessions).isEqualTo(1);
        });

    assertThat(userSessionRepository.findAll())
        .extracting(UserSession::getKeycloakSessionId)
        .containsExactly("sid-active-recent");
    assertThat(sessionEventRepository.findAll()).hasSize(1);
  }
}
