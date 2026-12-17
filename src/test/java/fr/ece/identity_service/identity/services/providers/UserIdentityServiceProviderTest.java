package fr.ece.identity_service.identity.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenAccountProperties;
import fr.ece.identity_service.configs.properties.AspenUsernameProperties;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.KeycloakSyncStatus;
import fr.ece.identity_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.identity_service.identity.dtos.request.UserIdentityUpdateRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.mapper.UserIdentityMapper;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class UserIdentityServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-05T10:15:30Z");

  @Mock private UserIdentityRepository userIdentityRepository;
  @Mock private AuditService auditService;
  @Mock private KeycloakAdminService keycloakAdminService;

  private UserIdentityMapper userIdentityMapper;
  private UserIdentityServiceProvider serviceProvider;

  @BeforeEach
  void setUp() {
    userIdentityMapper = Mappers.getMapper(UserIdentityMapper.class);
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
    serviceProvider =
        new UserIdentityServiceProvider(
            userIdentityRepository,
            userIdentityMapper,
            auditService,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            new AspenUsernameProperties(
                List.of("admin", "root", "system"), 3, 64, "^[a-z0-9][a-z0-9._-]{2,63}$", 5),
            keycloakAdminService,
            txTemplate,
            new SimpleMeterRegistry(),
            new AspenAccountProperties(
                "PENDING_VERIFICATION",
                true,
                java.time.Duration.ofDays(30),
                java.time.Duration.ofHours(12),
                java.time.Duration.ofMinutes(5),
                java.time.Duration.ofHours(12)));
  }

  @Test
  void shouldNormalizeEmailAndCreatePendingIdentityWithImmutableUuidAndDefaultStandardType() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest(
            "  Alice.Doe@Example.COM ", "alice.doe", "  Alice ", "  Doe ", "   ", null);
    UUID generatedId = UUID.randomUUID();

    when(userIdentityRepository.existsByEmail("alice.doe@example.com")).thenReturn(false);
    when(userIdentityRepository.saveAndFlush(any(UserIdentity.class)))
        .thenAnswer(
            invocation -> {
              UserIdentity entity = invocation.getArgument(0);
              entity.setId(generatedId);
              return entity;
            });

    UserIdentityResponse response = serviceProvider.create(request);

    ArgumentCaptor<UserIdentity> captor = ArgumentCaptor.forClass(UserIdentity.class);
    verify(userIdentityRepository).saveAndFlush(captor.capture());
    UserIdentity persisted = captor.getValue();

    assertThat(persisted.getEmail()).isEqualTo("alice.doe@example.com");
    assertThat(persisted.getUsername()).isEqualTo("alice.doe");
    assertThat(persisted.isEmailVerified()).isFalse();
    assertThat(persisted.getFirstName()).isEqualTo("Alice");
    assertThat(persisted.getLastName()).isEqualTo("Doe");
    assertThat(persisted.getPhoneNumber()).isNull();
    assertThat(persisted.getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
    assertThat(persisted.getAccountType()).isEqualTo(AccountType.STANDARD);
    assertThat(persisted.getKeycloakUserId()).isNull();
    assertThat(persisted.getCreatedAt()).isEqualTo(FIXED_NOW);
    assertThat(persisted.getUpdatedAt()).isEqualTo(FIXED_NOW);

    assertThat(response.id()).isEqualTo(generatedId);
    assertThat(response.email()).isEqualTo("alice.doe@example.com");
    assertThat(response.status()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
    assertThat(response.accountType()).isEqualTo(AccountType.STANDARD);
  }

  @Test
  void shouldRejectPrivilegedAccountTypeAssignmentAtCreation() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest(
            "Alice.Doe@Example.COM",
            "alice.doe",
            "Alice",
            "Doe",
            "+33612345678",
            AccountType.ADMIN);

    assertThatThrownBy(() -> serviceProvider.create(request))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.PERMISSION_DENIED));

    verify(userIdentityRepository, never()).existsByEmail(any());
    verify(userIdentityRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldRejectDuplicateEmailBeforePersisting() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest(
            "Alice.Doe@Example.COM",
            "alice.doe",
            "Alice",
            "Doe",
            "+33612345678",
            AccountType.STANDARD);

    when(userIdentityRepository.existsByEmail("alice.doe@example.com")).thenReturn(true);

    assertThatThrownBy(() -> serviceProvider.create(request))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS));

    verify(userIdentityRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldTranslateConcurrentUniqueViolationToEmailAlreadyExists() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest(
            "alice@example.com", "alice", "Alice", "Doe", null, AccountType.STANDARD);

    when(userIdentityRepository.existsByEmail("alice@example.com")).thenReturn(false);
    when(userIdentityRepository.saveAndFlush(any(UserIdentity.class)))
        .thenThrow(new DataIntegrityViolationException("duplicate key"));

    assertThatThrownBy(() -> serviceProvider.create(request))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS));
  }

  @Test
  void shouldAutoGenerateUsernameFromEmailAndResolveCollisionsWhenAbsent() {
    UUID generatedId = UUID.randomUUID();
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest("bob@example.com", null, "Bob", "Martin", null, null);

    when(userIdentityRepository.existsByEmail("bob@example.com")).thenReturn(false);
    when(userIdentityRepository.existsByUsername("bob")).thenReturn(true);
    when(userIdentityRepository.existsByUsername("bob-1")).thenReturn(false);
    when(userIdentityRepository.saveAndFlush(any(UserIdentity.class)))
        .thenAnswer(
            invocation -> {
              UserIdentity entity = invocation.getArgument(0);
              entity.setId(generatedId);
              return entity;
            });

    UserIdentityResponse response = serviceProvider.create(request);

    assertThat(response.username()).isEqualTo("bob-1");
  }

  @Test
  void shouldRejectReservedUsernameAtCreation() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest("admin@example.com", "admin", "Admin", "Root", null, null);

    assertThatThrownBy(() -> serviceProvider.create(request))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.USERNAME_RESERVED));

    verify(userIdentityRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldRejectDuplicateUsernameAtCreation() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest("alice@example.com", "alice", "Alice", "Doe", null, null);

    when(userIdentityRepository.existsByUsername("alice")).thenReturn(true);

    assertThatThrownBy(() -> serviceProvider.create(request))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.USERNAME_ALREADY_EXISTS));

    verify(userIdentityRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldRejectInvalidUsernameFormatAtCreation() {
    UserIdentityCreateRequest request =
        new UserIdentityCreateRequest("alice@example.com", "Alice Doe", "Alice", "Doe", null, null);

    assertThatThrownBy(() -> serviceProvider.create(request))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));

    verify(userIdentityRepository, never()).saveAndFlush(any());
  }

  @Test
  void shouldReturnProfileForActiveUserResolvedByKeycloakSubject() {
    UUID identityId = UUID.randomUUID();
    UserIdentity activeIdentity =
        UserIdentity.builder()
            .id(identityId)
            .keycloakUserId("kc-sub-123")
            .email("alice@example.com")
            .emailVerified(true)
            .firstName("Alice")
            .lastName("Doe")
            .phoneNumber("+33612345678")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    when(userIdentityRepository.findByKeycloakUserId("kc-sub-123"))
        .thenReturn(Optional.of(activeIdentity));

    UserIdentityResponse response = serviceProvider.getByKeycloakSubject(" kc-sub-123 ");

    assertThat(response.id()).isEqualTo(identityId);
    assertThat(response.email()).isEqualTo("alice@example.com");
    assertThat(response.emailVerified()).isTrue();
    assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE);
  }

  @Test
  void shouldRejectMissingOrBlankKeycloakSubject() {
    assertThatThrownBy(() -> serviceProvider.getByKeycloakSubject("   "))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED));
  }

  @Test
  void shouldReturnIdentityNotFoundWhenSubjectIsNotLinked() {
    when(userIdentityRepository.findByKeycloakUserId("unknown-sub")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> serviceProvider.getByKeycloakSubject("unknown-sub"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.IDENTITY_NOT_FOUND));
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountStatus.class,
      names = {"PENDING_VERIFICATION", "SUSPENDED", "DISABLED", "DELETED", "ANONYMIZED"})
  void shouldBlockNonActiveAccountOnMeLookup(AccountStatus blockedStatus) {
    UserIdentity identity =
        UserIdentity.builder()
            .id(UUID.randomUUID())
            .keycloakUserId("kc-sub-blocked")
            .email("blocked@example.com")
            .emailVerified(false)
            .firstName("Bob")
            .lastName("Martin")
            .status(blockedStatus)
            .accountType(AccountType.STANDARD)
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    when(userIdentityRepository.findByKeycloakUserId("kc-sub-blocked"))
        .thenReturn(Optional.of(identity));

    assertThatThrownBy(() -> serviceProvider.getByKeycloakSubject("kc-sub-blocked"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.PERMISSION_DENIED));
  }

  @Test
  void shouldPartiallyUpdateProfileAndApplyVerifiedEmailChange() {
    UUID identityId = UUID.randomUUID();
    UserIdentity activeIdentity =
        UserIdentity.builder()
            .id(identityId)
            .keycloakUserId("kc-active")
            .email("old@example.com")
            .pendingEmail("new@example.com")
            .emailVerified(true)
            .firstName("Alice")
            .lastName("Doe")
            .phoneNumber("+33600000001")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    when(userIdentityRepository.findByKeycloakUserId("kc-active"))
        .thenReturn(Optional.of(activeIdentity));
    when(userIdentityRepository.findById(identityId)).thenReturn(Optional.of(activeIdentity));
    when(userIdentityRepository.existsByEmail("new@example.com")).thenReturn(false);
    when(userIdentityRepository.saveAndFlush(any(UserIdentity.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    UserIdentityResponse patched =
        serviceProvider.updateProfileByKeycloakSubject(
            "kc-active", new UserIdentityUpdateRequest("  Alicia ", null, "", null));

    assertThat(patched.firstName()).isEqualTo("Alicia");
    assertThat(patched.lastName()).isEqualTo("Doe");
    assertThat(patched.phoneNumber()).isNull();
    assertThat(patched.keycloakSyncStatus()).isEqualTo(KeycloakSyncStatus.SYNCED);
    assertThat(patched.keycloakProfileSyncedAt()).isEqualTo(FIXED_NOW);
    verify(keycloakAdminService).updateUserProfile("kc-active", "Alicia", "Doe");

    UserIdentityResponse emailUpdated =
        serviceProvider.applyVerifiedEmailChange(identityId, "  NEW@example.com ");
    assertThat(emailUpdated.email()).isEqualTo("new@example.com");
    assertThat(emailUpdated.pendingEmail()).isNull();
    assertThat(emailUpdated.emailVerified()).isTrue();
  }

  @Test
  void shouldMarkKeycloakSyncFailedWithoutFailingLocalUpdate() {
    UUID identityId = UUID.randomUUID();
    UserIdentity activeIdentity =
        UserIdentity.builder()
            .id(identityId)
            .keycloakUserId("kc-active")
            .email("old@example.com")
            .emailVerified(true)
            .firstName("Alice")
            .lastName("Doe")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    when(userIdentityRepository.findByKeycloakUserId("kc-active"))
        .thenReturn(Optional.of(activeIdentity));
    when(userIdentityRepository.findById(identityId)).thenReturn(Optional.of(activeIdentity));
    when(userIdentityRepository.saveAndFlush(any(UserIdentity.class)))
        .thenAnswer(inv -> inv.getArgument(0));
    org.mockito.Mockito.doThrow(
            new KeycloakOperationException(
                true, ErrorCode.DEPENDENCY_UNAVAILABLE, "KEYCLOAK_HTTP_503", "kc down"))
        .when(keycloakAdminService)
        .updateUserProfile("kc-active", "Alicia", "Doe");

    UserIdentityResponse patched =
        serviceProvider.updateProfileByKeycloakSubject(
            "kc-active", new UserIdentityUpdateRequest("Alicia", null, null, null));

    assertThat(patched.firstName()).isEqualTo("Alicia");
    assertThat(patched.keycloakSyncStatus()).isEqualTo(KeycloakSyncStatus.FAILED);
    assertThat(patched.keycloakProfileSyncedAt()).isNull();
  }

  @Test
  void shouldNotCallKeycloakWhenNamesAreUnchangedAndShouldNormalizePhone() {
    UUID identityId = UUID.randomUUID();
    UserIdentity activeIdentity =
        UserIdentity.builder()
            .id(identityId)
            .keycloakUserId("kc-active")
            .email("old@example.com")
            .emailVerified(true)
            .firstName("Alice")
            .lastName("Doe")
            .phoneNumber("+33600000001")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    when(userIdentityRepository.findByKeycloakUserId("kc-active"))
        .thenReturn(Optional.of(activeIdentity));
    when(userIdentityRepository.saveAndFlush(any(UserIdentity.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    UserIdentityResponse patched =
        serviceProvider.updateProfileByKeycloakSubject(
            "kc-active", new UserIdentityUpdateRequest(null, null, "+33 6 11 22 33 44", null));

    assertThat(patched.phoneNumber()).isEqualTo("+33611223344");
    assertThat(patched.keycloakSyncStatus()).isEqualTo(KeycloakSyncStatus.SYNCED);
    verify(keycloakAdminService, never()).updateUserProfile(any(), any(), any());
  }

  @Test
  void shouldUpdateDisplayNameLocallyWithoutReplicatingToKeycloak() {
    UUID identityId = UUID.randomUUID();
    UserIdentity activeIdentity =
        UserIdentity.builder()
            .id(identityId)
            .keycloakUserId("kc-active")
            .email("alice@example.com")
            .emailVerified(true)
            .firstName("Alice")
            .lastName("Doe")
            .status(AccountStatus.ACTIVE)
            .accountType(AccountType.STANDARD)
            .createdAt(FIXED_NOW)
            .updatedAt(FIXED_NOW)
            .build();

    when(userIdentityRepository.findByKeycloakUserId("kc-active"))
        .thenReturn(Optional.of(activeIdentity));
    when(userIdentityRepository.saveAndFlush(any(UserIdentity.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    UserIdentityResponse patched =
        serviceProvider.updateProfileByKeycloakSubject(
            "kc-active", new UserIdentityUpdateRequest(null, null, null, "  Alice  the  Great "));

    assertThat(patched.displayName()).isEqualTo("Alice the Great");
    assertThat(patched.firstName()).isEqualTo("Alice");
    // ID-S01 : champ purement local, jamais répliqué vers Keycloak (R05).
    verify(keycloakAdminService, never()).updateUserProfile(any(), any(), any());
  }

  @Test
  @SuppressWarnings("unchecked")
  void shouldClampPaginationSizeAndRejectUnknownSortField() {
    when(userIdentityRepository.findAll(any(Specification.class), any(Pageable.class)))
        .thenAnswer(inv -> new PageImpl<>(List.of(), inv.getArgument(1), 0));

    PageResponse<UserIdentityResponse> page =
        serviceProvider.searchIdentities(null, null, null, -2, 500, "createdAt,asc");

    assertThat(page.page()).isEqualTo(0);
    assertThat(page.size()).isEqualTo(UserIdentityServiceProvider.MAX_PAGE_SIZE);

    assertThatThrownBy(
            () -> serviceProvider.searchIdentities(null, null, null, 0, 20, "passwordHash,asc"))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));
  }
}
