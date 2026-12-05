package fr.ece.security_service.account.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.security_service.account.entities.AccountOperation;
import fr.ece.security_service.account.mapper.AccountOperationMapper;
import fr.ece.security_service.account.repository.AccountLifecycleHistoryRepository;
import fr.ece.security_service.account.repository.AccountOperationRepository;
import fr.ece.security_service.audit.services.AuditService;
import fr.ece.security_service.configs.properties.AspenOperationsProperties;
import fr.ece.security_service.enums.AccountStatus;
import fr.ece.security_service.enums.AccountType;
import fr.ece.security_service.enums.OperationStatus;
import fr.ece.security_service.enums.OperationType;
import fr.ece.security_service.enums.TargetSystem;
import fr.ece.security_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.security_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.security_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.security_service.identity.services.UserIdentityService;
import fr.ece.security_service.keycloak.dtos.request.KeycloakCreateUserRequest;
import fr.ece.security_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.security_service.keycloak.services.KeycloakAdminService;
import java.time.Clock;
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
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class AccountOperationServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-05T11:00:00Z");

  @Mock private UserIdentityService userIdentityService;
  @Mock private KeycloakAdminService keycloakAdminService;
  @Mock private AccountOperationRepository accountOperationRepository;
  @Mock private AccountLifecycleHistoryRepository accountLifecycleHistoryRepository;
  @Mock private AuditService auditService;

  private AccountOperationServiceProvider provider;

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
        new AccountOperationServiceProvider(
            userIdentityService,
            keycloakAdminService,
            accountOperationRepository,
            accountLifecycleHistoryRepository,
            Mappers.getMapper(AccountOperationMapper.class),
            auditService,
            txTemplate,
            new AspenOperationsProperties(
                new AspenOperationsProperties.RetryProperties(3, 1000L, 2.0d)),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
  }

  @Test
  void shouldRecoverWhenStep3LocalPersistenceFailsWithoutCreatingDuplicateInKeycloak() {
    UUID identityId = UUID.randomUUID();
    UUID opId = UUID.randomUUID();

    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest("alice@example.com", "Alice", "Doe", null, null);
    UserIdentityResponse pendingResponse =
        new UserIdentityResponse(
            identityId,
            "alice@example.com",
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

    AccountOperation storedOp =
        AccountOperation.builder()
            .id(opId)
            .userId(identityId)
            .operationType(OperationType.CREATE_IDENTITY)
            .targetSystem(TargetSystem.KEYCLOAK)
            .status(OperationStatus.PENDING)
            .attemptCount(0)
            .idempotencyKey("idem-recover")
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    UserIdentityAccountView unlinkedView =
        new UserIdentityAccountView(
            identityId,
            null,
            "alice@example.com",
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

    when(accountOperationRepository.findByOperationTypeAndIdempotencyKey(
            OperationType.CREATE_IDENTITY, "idem-recover"))
        .thenReturn(Optional.empty());
    when(userIdentityService.create(request)).thenReturn(pendingResponse);
    when(accountOperationRepository.saveAndFlush(any(AccountOperation.class)))
        .thenAnswer(
            inv -> {
              AccountOperation arg = inv.getArgument(0);
              if (arg.getId() == null) {
                arg.setId(opId);
              }
              storedOp.setStatus(arg.getStatus());
              storedOp.setAttemptCount(arg.getAttemptCount());
              storedOp.setNextRetryAt(arg.getNextRetryAt());
              storedOp.setLastErrorCode(arg.getLastErrorCode());
              storedOp.setLastErrorMessage(arg.getLastErrorMessage());
              return storedOp;
            });
    when(accountOperationRepository.findById(opId)).thenReturn(Optional.of(storedOp));
    when(accountOperationRepository.findByIdForUpdateSkipLocked(opId))
        .thenReturn(Optional.of(storedOp));
    when(userIdentityService.getAccountViewById(identityId)).thenReturn(unlinkedView);

    // 1st attempt: Keycloak creates user, Step 3 local DB fails
    when(keycloakAdminService.findByAspenIdentityId(identityId)).thenReturn(Optional.empty());
    when(keycloakAdminService.createUser(any(KeycloakCreateUserRequest.class)))
        .thenReturn("kc-user-77");
    when(userIdentityService.linkKeycloakUserId(identityId, "kc-user-77"))
        .thenThrow(new QueryTimeoutException("DB lock timeout"))
        .thenReturn(pendingResponse);

    assertThatThrownBy(
            () ->
                provider.createIdentityAndLinkKeycloak(
                    request, "idem-recover", "admin-1", "trace-1"))
        .isInstanceOf(QueryTimeoutException.class);

    assertThat(storedOp.getStatus()).isEqualTo(OperationStatus.FAILED);
    assertThat(storedOp.getLastErrorCode()).isEqualTo("LOCAL_PERSISTENCE_ERROR");
    assertThat(storedOp.getNextRetryAt()).isNotNull();

    // 2nd attempt via retryCreateIdentityOperation: Keycloak finds existing user by aspenIdentityId
    when(keycloakAdminService.findByAspenIdentityId(identityId))
        .thenReturn(
            Optional.of(
                new KeycloakUserRepresentation(
                    "kc-user-77",
                    "alice@example.com",
                    "alice@example.com",
                    false,
                    true,
                    "Alice",
                    "Doe",
                    Map.of("aspenIdentityId", List.of(identityId.toString())))));

    UserIdentityResponse recovered = provider.retryCreateIdentityOperation(opId);

    assertThat(recovered.id()).isEqualTo(identityId);
    assertThat(recovered.operationId()).isEqualTo(opId);
    assertThat(storedOp.getStatus()).isEqualTo(OperationStatus.COMPLETED);
    // createUser called only once (no duplicate!)
    verify(keycloakAdminService).createUser(any());
    verify(keycloakAdminService, never()).setUserEnabled(any(), any(Boolean.class));
  }
}
