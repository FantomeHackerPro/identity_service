package fr.ece.identity_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.account.entities.AccountOperation;
import fr.ece.identity_service.account.repository.AccountOperationRepository;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.OperationType;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class ActivationServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-05T11:00:00Z");

  @Mock private UserIdentityService userIdentityService;
  @Mock private KeycloakAdminService keycloakAdminService;
  @Mock private AccountOperationRepository accountOperationRepository;
  @Mock private AuditService auditService;

  private ActivationServiceProvider provider;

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
        new ActivationServiceProvider(
            userIdentityService,
            keycloakAdminService,
            accountOperationRepository,
            auditService,
            txTemplate,
            new AspenAccountProperties(
                "PENDING_VERIFICATION",
                true,
                Duration.ofDays(30),
                Duration.ofHours(12),
                Duration.ofMinutes(5),
                null),
            new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldResendCombinedActivationLinkAndRecordOperation() {
    UUID identityId = UUID.randomUUID();
    UUID opId = UUID.randomUUID();
    when(userIdentityService.getAccountViewById(identityId))
        .thenReturn(pendingView(identityId, "kc-act-1"));
    when(userIdentityService.getActivationLastSentAt(identityId)).thenReturn(Optional.empty());
    when(userIdentityService.markActivationSent(identityId))
        .thenReturn(pendingResponse(identityId));
    when(accountOperationRepository.save(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation arg = inv.getArgument(0);
              arg.setId(opId);
              return arg;
            });

    UserIdentityResponse response = provider.resendActivation(identityId, "admin-1", "trace-1");

    verify(keycloakAdminService)
        .executeActionsEmail(
            eq("kc-act-1"), eq(List.of("VERIFY_EMAIL", "UPDATE_PASSWORD")), eq(43200L));
    verify(userIdentityService).markActivationSent(identityId);
    ArgumentCaptor<AccountOperation> captor = ArgumentCaptor.forClass(AccountOperation.class);
    verify(accountOperationRepository).save(captor.capture());
    assertThat(captor.getValue().getOperationType()).isEqualTo(OperationType.RESEND_ACTIVATION);
    assertThat(response.operationId()).isEqualTo(opId);
    verify(auditService).recordSuccess(any());
  }

  @Test
  void shouldRejectResendWithinCooldownWindow() {
    UUID identityId = UUID.randomUUID();
    when(userIdentityService.getAccountViewById(identityId))
        .thenReturn(pendingView(identityId, "kc-act-1"));
    when(userIdentityService.getActivationLastSentAt(identityId))
        .thenReturn(Optional.of(FIXED_NOW.minus(Duration.ofMinutes(1))));

    assertThatThrownBy(() -> provider.resendActivation(identityId, "admin-1", "trace-1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.RATE_LIMIT_EXCEEDED));

    verify(keycloakAdminService, never()).executeActionsEmail(any(), anyList(), anyLong());
  }

  @Test
  void shouldRejectResendWhenIdentityNotPendingVerification() {
    UUID identityId = UUID.randomUUID();
    when(userIdentityService.getAccountViewById(identityId))
        .thenReturn(
            new UserIdentityAccountView(
                identityId,
                "kc-act-1",
                "bob@example.com",
                "bob",
                null,
                null,
                true,
                "Bob",
                "Doe",
                null,
                AccountStatus.ACTIVE,
                AccountType.STANDARD,
                FIXED_NOW,
                FIXED_NOW,
                null));

    assertThatThrownBy(() -> provider.resendActivation(identityId, "admin-1", "trace-1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    verify(keycloakAdminService, never()).executeActionsEmail(any(), anyList(), anyLong());
  }

  @Test
  void shouldRejectResendWhenIdentityNotLinkedToKeycloak() {
    UUID identityId = UUID.randomUUID();
    when(userIdentityService.getAccountViewById(identityId))
        .thenReturn(pendingView(identityId, null));

    assertThatThrownBy(() -> provider.resendActivation(identityId, "admin-1", "trace-1"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));

    verify(keycloakAdminService, never()).executeActionsEmail(any(), anyList(), anyLong());
  }

  private static UserIdentityAccountView pendingView(UUID identityId, String keycloakUserId) {
    return new UserIdentityAccountView(
        identityId,
        keycloakUserId,
        "alice@example.com",
        "alice",
        null,
        null,
        false,
        "Alice",
        "Doe",
        null,
        AccountStatus.PENDING_VERIFICATION,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        null);
  }

  private static UserIdentityResponse pendingResponse(UUID identityId) {
    return new UserIdentityResponse(
        identityId,
        "alice@example.com",
        "alice",
        null,
        false,
        "Alice",
        "Doe",
        null,
        null,
        AccountStatus.PENDING_VERIFICATION,
        AccountType.STANDARD,
        FIXED_NOW,
        FIXED_NOW,
        null,
        null,
        null);
  }
}
