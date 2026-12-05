package fr.ece.security_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import fr.ece.security_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.security_service.account.repository.AccountOperationRepository;
import fr.ece.security_service.audit.services.AuditService;
import fr.ece.security_service.configs.exception.ApiException;
import fr.ece.security_service.configs.exception.ErrorCode;
import fr.ece.security_service.configs.properties.AspenAccountProperties;
import fr.ece.security_service.configs.properties.AspenOperationsProperties;
import fr.ece.security_service.enums.AccountStatus;
import fr.ece.security_service.enums.AccountType;
import fr.ece.security_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.security_service.identity.services.UserIdentityService;
import fr.ece.security_service.keycloak.services.KeycloakAdminService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
            new AspenAccountProperties("PENDING_VERIFICATION", true, Duration.ofDays(30)),
            new AspenOperationsProperties(
                new AspenOperationsProperties.RetryProperties(3, 1000L, 2.0d)),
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

  private UserIdentityAccountView viewWithStatus(UUID id, AccountStatus status, Instant deletedAt) {
    return new UserIdentityAccountView(
        id,
        "kc-1",
        "user@example.com",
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
