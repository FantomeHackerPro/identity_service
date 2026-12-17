package fr.ece.identity_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class AccountLifecycleServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-05T15:00:00Z");

  @Mock private UserIdentityService userIdentityService;
  @Mock private KeycloakAdminService keycloakAdminService;
  @Mock private AccountOperationRepository accountOperationRepository;
  @Mock private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Mock private AuditService auditService;

  private AccountLifecycleServiceProvider provider;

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
        new AccountLifecycleServiceProvider(
            userIdentityService,
            keycloakAdminService,
            accountOperationRepository,
            accountLifecycleHistoryRepository,
            auditService,
            txTemplate,
            new AspenAccountProperties(
                "PENDING_VERIFICATION",
                true,
                Duration.ofDays(30),
                Duration.ofHours(12),
                Duration.ofMinutes(5),
                null),
            new AspenOperationsProperties(
                new AspenOperationsProperties.RetryProperties(3, 1000L, 2.0d), null),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldRequireReasonForSuspension() {
    assertThatThrownBy(() -> provider.suspend(UUID.randomUUID(), "   ", null, "admin-1", "trace-1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));
  }

  @Test
  void shouldRejectForbiddenStateTransitionsAndExpiredGracePeriod() {
    UUID id = UUID.randomUUID();

    // PENDING_VERIFICATION cannot be suspended or reactivated directly
    when(userIdentityService.getAccountViewById(id))
        .thenReturn(viewWithStatus(id, AccountStatus.PENDING_VERIFICATION, null));
    assertThatThrownBy(() -> provider.suspend(id, "Policy breach", null, "admin-1", "t1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    assertThatThrownBy(() -> provider.reactivate(id, "Force", null, "admin-1", "t1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    // ANONYMIZED cannot transition to any state
    when(userIdentityService.getAccountViewById(id))
        .thenReturn(viewWithStatus(id, AccountStatus.ANONYMIZED, null));
    assertThatThrownBy(() -> provider.reactivate(id, "Restore", null, "admin-1", "t1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    // DELETED past 30-day grace period cannot be reactivated
    when(userIdentityService.getAccountViewById(id))
        .thenReturn(
            viewWithStatus(id, AccountStatus.DELETED, FIXED_NOW.minus(Duration.ofDays(31))));
    assertThatThrownBy(() -> provider.reactivate(id, "Too late", null, "admin-1", "t1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
  }

  @Test
  void shouldApplyDurableRestrictionBeforeRemoteRevocation() {
    // ASP-ID-INC-12-010 / WP-ID-032 (Security-First) : la restriction durable locale
    // (applyLifecycleTransition + historique) commit AVANT setUserEnabled(false)/revokeSessions.
    UUID id = UUID.randomUUID();
    UUID opId = UUID.randomUUID();
    AtomicReference<AccountOperation> storedOp = new AtomicReference<>();

    when(userIdentityService.getAccountViewById(id))
        .thenReturn(viewWithStatus(id, AccountStatus.ACTIVE, null));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation arg = inv.getArgument(0);
              arg.setId(opId);
              storedOp.set(arg);
              return arg;
            });
    when(userIdentityService.applyLifecycleTransition(eq(id), eq(AccountStatus.SUSPENDED), any()))
        .thenReturn(identityResponse(id, AccountStatus.SUSPENDED));
    when(accountOperationRepository.findById(opId))
        .thenAnswer(inv -> java.util.Optional.of(storedOp.get()));

    provider.suspend(id, "Policy breach", null, "admin-1", "trace-sec-first");

    InOrder order = inOrder(userIdentityService, keycloakAdminService);
    order
        .verify(userIdentityService)
        .applyLifecycleTransition(eq(id), eq(AccountStatus.SUSPENDED), any());
    order.verify(keycloakAdminService).setUserEnabled("kc-1", false);
    order.verify(keycloakAdminService).revokeSessions("kc-1");

    assertThat(storedOp.get().getStatus()).isEqualTo(OperationStatus.COMPLETED);
  }

  @Test
  void shouldKeepDurableRestrictionWhenRemoteRevocationFails() {
    // ASP-ID-INC-12-010/013 : échec distant après restriction durable → compte déjà bloqué
    // côté Identity, opération FAILED rejouable (attempt+retry), aucune réactivation implicite.
    UUID id = UUID.randomUUID();
    UUID opId = UUID.randomUUID();
    AtomicReference<AccountOperation> storedOp = new AtomicReference<>();

    when(userIdentityService.getAccountViewById(id))
        .thenReturn(viewWithStatus(id, AccountStatus.ACTIVE, null));
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation arg = inv.getArgument(0);
              arg.setId(opId);
              storedOp.set(arg);
              return arg;
            });
    when(userIdentityService.applyLifecycleTransition(eq(id), eq(AccountStatus.DISABLED), any()))
        .thenReturn(identityResponse(id, AccountStatus.DISABLED));
    doThrow(
            new KeycloakOperationException(
                true, ErrorCode.DEPENDENCY_UNAVAILABLE, "KC_UNAVAILABLE", "Keycloak down"))
        .when(keycloakAdminService)
        .setUserEnabled("kc-1", false);
    when(accountOperationRepository.findById(opId))
        .thenAnswer(inv -> java.util.Optional.of(storedOp.get()));

    assertThatThrownBy(() -> provider.disable(id, "Abuse", null, "admin-1", "trace-fail"))
        .isInstanceOf(KeycloakOperationException.class);

    verify(userIdentityService).applyLifecycleTransition(eq(id), eq(AccountStatus.DISABLED), any());
    verify(keycloakAdminService, never()).revokeSessions(any());
    assertThat(storedOp.get().getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(storedOp.get().getNextRetryAt()).isNotNull();
  }

  private UserIdentityResponse identityResponse(UUID id, AccountStatus status) {
    return new UserIdentityResponse(
        id,
        "user@example.com",
        "user",
        null,
        true,
        "User",
        "Test",
        null,
        null,
        status,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        null,
        null,
        null);
  }

  private UserIdentityAccountView viewWithStatus(UUID id, AccountStatus status, Instant deletedAt) {
    return new UserIdentityAccountView(
        id,
        "kc-1",
        "user@example.com",
        "user",
        null,
        null,
        true,
        "User",
        "Test",
        null,
        status,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        deletedAt);
  }
}
