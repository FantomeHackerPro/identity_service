package fr.ece.identity_service.session.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenSessionProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import fr.ece.identity_service.session.dtos.response.SessionRevocationResponse;
import fr.ece.identity_service.session.entities.SessionStatus;
import fr.ece.identity_service.session.entities.UserSession;
import fr.ece.identity_service.session.mapper.SessionEventMapper;
import fr.ece.identity_service.session.mapper.UserSessionMapper;
import fr.ece.identity_service.session.repository.SessionEventRepository;
import fr.ece.identity_service.session.repository.UserSessionRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class SessionServiceProviderTest {

  private static final Instant NOW = Instant.parse("2026-12-06T04:00:00Z");

  @Mock private UserIdentityService userIdentityService;
  @Mock private KeycloakAdminService keycloakAdminService;
  @Mock private UserSessionRepository userSessionRepository;
  @Mock private SessionEventRepository sessionEventRepository;
  @Mock private AuditService auditService;

  private SessionServiceProvider provider;
  private SimpleMeterRegistry meterRegistry;

  @BeforeEach
  void setUp() {
    TransactionTemplate txTemplate =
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
        new SessionServiceProvider(
            userIdentityService,
            keycloakAdminService,
            userSessionRepository,
            sessionEventRepository,
            Mappers.getMapper(UserSessionMapper.class),
            Mappers.getMapper(SessionEventMapper.class),
            auditService,
            txTemplate,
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
                Duration.ofSeconds(90)),
            Clock.fixed(NOW, ZoneOffset.UTC),
            meterRegistry = new SimpleMeterRegistry());
  }

  @Test
  void shouldMarkActiveSessionsUnknownAndNeverExpiredOrRevokedWhenKeycloakUnavailable() {
    UUID identityId = UUID.randomUUID();
    UserIdentityAccountView user =
        new UserIdentityAccountView(
            identityId,
            "kc-user-1",
            "alice@aspen.dev",
            "alice",
            null,
            null,
            true,
            "Alice",
            "Doe",
            null,
            AccountStatus.ACTIVE,
            AccountType.STANDARD,
            NOW,
            NOW,
            null);

    UserSession activeLocal =
        UserSession.builder()
            .id(UUID.randomUUID())
            .keycloakSessionId("sid-1")
            .userIdentityId(identityId)
            .startedAt(NOW.minusSeconds(600))
            .status(SessionStatus.ACTIVE)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build();

    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-user-1")).thenReturn(user);
    when(keycloakAdminService.listUserSessions("kc-user-1"))
        .thenThrow(
            new KeycloakOperationException(
                true, ErrorCode.DEPENDENCY_UNAVAILABLE, "KEYCLOAK_HTTP_503", "Keycloak down"));
    when(userSessionRepository.findByUserIdentityIdAndStatus(identityId, SessionStatus.ACTIVE))
        .thenReturn(List.of(activeLocal));

    assertThatThrownBy(() -> provider.listMySessions("kc-user-1", "sid-1", 0, 20))
        .isInstanceOf(KeycloakOperationException.class);

    assertThat(activeLocal.getStatus()).isEqualTo(SessionStatus.UNKNOWN);
    assertThat(activeLocal.getEndedAt()).isNull();
    verify(sessionEventRepository).save(any());
  }

  @Test
  void shouldRevokeOtherSessionsWhilePreservingCurrentSid() {
    UUID identityId = UUID.randomUUID();
    UserIdentityAccountView user =
        new UserIdentityAccountView(
            identityId,
            "kc-user-2",
            "bob@aspen.dev",
            "bob",
            null,
            null,
            true,
            "Bob",
            "Martin",
            null,
            AccountStatus.ACTIVE,
            AccountType.STANDARD,
            NOW,
            NOW,
            null);

    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-user-2")).thenReturn(user);
    when(keycloakAdminService.listUserSessions("kc-user-2"))
        .thenReturn(
            List.of(
                new KeycloakUserSessionRepresentation(
                    "sid-current",
                    "bob@aspen.dev",
                    "kc-user-2",
                    "10.0.0.1",
                    NOW.minusSeconds(300).toEpochMilli(),
                    NOW.toEpochMilli(),
                    Map.of("c1", "aspen-frontend"),
                    false),
                new KeycloakUserSessionRepresentation(
                    "sid-other-1",
                    "bob@aspen.dev",
                    "kc-user-2",
                    "10.0.0.2",
                    NOW.minusSeconds(900).toEpochMilli(),
                    NOW.minusSeconds(100).toEpochMilli(),
                    Map.of("c1", "aspen-frontend"),
                    false)));
    when(keycloakAdminService.revokeSession("sid-other-1")).thenReturn(true);
    when(userSessionRepository.findByKeycloakSessionId("sid-other-1")).thenReturn(Optional.empty());

    SessionRevocationResponse response =
        provider.revokeMyOtherSessions("kc-user-2", "sid-current", "corr-1");

    assertThat(response.revokedCount()).isEqualTo(1);
    assertThat(response.currentPreserved()).isTrue();
    verify(keycloakAdminService, never()).revokeSession("sid-current");
    verify(keycloakAdminService).revokeSession("sid-other-1");
    verify(auditService).recordSuccess(any());
    assertThat(
            meterRegistry
                .get("aspen.session.revocations")
                .tags("scope", "OWN_OTHERS", "outcome", "success")
                .counter()
                .count())
        .isEqualTo(1.0);
  }

  @Test
  void shouldCountRevocationFailureMetricWhenKeycloakUnavailable() {
    UUID identityId = UUID.randomUUID();
    UserIdentityAccountView user =
        new UserIdentityAccountView(
            identityId,
            "kc-user-3",
            "carol@aspen.dev",
            "carol",
            null,
            null,
            true,
            "Carol",
            "Dev",
            null,
            AccountStatus.ACTIVE,
            AccountType.STANDARD,
            NOW,
            NOW,
            null);
    UserSession session =
        UserSession.builder()
            .id(UUID.randomUUID())
            .userIdentityId(identityId)
            .keycloakSessionId("sid-x")
            .status(SessionStatus.ACTIVE)
            .build();

    when(userIdentityService.getActiveAccountViewByKeycloakSubject("kc-user-3")).thenReturn(user);
    when(userSessionRepository.findByIdAndUserIdentityId(session.getId(), identityId))
        .thenReturn(Optional.of(session));
    when(keycloakAdminService.revokeSession("sid-x"))
        .thenThrow(
            new KeycloakOperationException(
                true, ErrorCode.DEPENDENCY_UNAVAILABLE, "KEYCLOAK_UNAVAILABLE", "down"));

    assertThatThrownBy(() -> provider.revokeMySession("kc-user-3", session.getId(), "corr-2"))
        .isInstanceOf(KeycloakOperationException.class);
    assertThat(
            meterRegistry
                .get("aspen.session.revocations")
                .tags("scope", "OWN_SINGLE", "outcome", "failure")
                .counter()
                .count())
        .isEqualTo(1.0);
  }

  @Test
  void shouldRejectRevokeOtherSessionsWhenCurrentSidMissing() {
    assertThatThrownBy(() -> provider.revokeMyOtherSessions("kc-user-2", null, "corr-1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
    verify(keycloakAdminService, never()).revokeSession(eq("sid-current"));
  }
}
