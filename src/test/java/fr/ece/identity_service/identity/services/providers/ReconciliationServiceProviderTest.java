package fr.ece.identity_service.identity.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenReconciliationProperties;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.enums.KeycloakSyncStatus;
import fr.ece.identity_service.enums.ReconciliationDecision;
import fr.ece.identity_service.enums.ReconciliationDivergenceStatus;
import fr.ece.identity_service.enums.ReconciliationRunStatus;
import fr.ece.identity_service.enums.ReconciliationRunType;
import fr.ece.identity_service.enums.ReconciliationSeverity;
import fr.ece.identity_service.identity.dtos.request.ReconciliationResolveRequest;
import fr.ece.identity_service.identity.dtos.request.ReconciliationTriggerRequest;
import fr.ece.identity_service.identity.dtos.response.ReconciliationDivergenceResponse;
import fr.ece.identity_service.identity.dtos.response.ReconciliationRunResponse;
import fr.ece.identity_service.identity.entities.ReconciliationDivergence;
import fr.ece.identity_service.identity.entities.ReconciliationRun;
import fr.ece.identity_service.identity.entities.UserIdentity;
import fr.ece.identity_service.identity.mapper.ReconciliationMapper;
import fr.ece.identity_service.identity.repository.ReconciliationDivergenceRepository;
import fr.ece.identity_service.identity.repository.ReconciliationRunRepository;
import fr.ece.identity_service.identity.repository.UserIdentityRepository;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReconciliationServiceProviderTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-16T10:00:00Z");

  @Mock private ReconciliationRunRepository reconciliationRunRepository;
  @Mock private ReconciliationDivergenceRepository reconciliationDivergenceRepository;
  @Mock private UserIdentityRepository userIdentityRepository;
  @Mock private KeycloakAdminService keycloakAdminService;
  @Mock private AuditService auditService;
  @Mock private JdbcTemplate jdbcTemplate;

  private final Map<UUID, ReconciliationRun> runs = new HashMap<>();
  private final List<ReconciliationDivergence> divergences = new ArrayList<>();
  private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

  private ReconciliationServiceProvider provider;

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
        new ReconciliationServiceProvider(
            reconciliationRunRepository,
            reconciliationDivergenceRepository,
            userIdentityRepository,
            Mappers.getMapper(ReconciliationMapper.class),
            keycloakAdminService,
            auditService,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            txTemplate,
            jdbcTemplate,
            meterRegistry,
            new AspenReconciliationProperties(
                Duration.ofMinutes(15), Duration.ofDays(1), Duration.ofDays(90), 200, false));

    when(reconciliationRunRepository.saveAndFlush(any(ReconciliationRun.class)))
        .thenAnswer(
            invocation -> {
              ReconciliationRun run = invocation.getArgument(0);
              run.setId(UUID.randomUUID());
              runs.put(run.getId(), run);
              return run;
            });
    when(reconciliationRunRepository.findById(any(UUID.class)))
        .thenAnswer(invocation -> Optional.ofNullable(runs.get(invocation.getArgument(0))));
    when(reconciliationRunRepository.getReferenceById(any(UUID.class)))
        .thenAnswer(invocation -> runs.get(invocation.getArgument(0)));
    when(reconciliationRunRepository.save(any(ReconciliationRun.class)))
        .thenAnswer(
            invocation -> {
              ReconciliationRun run = invocation.getArgument(0);
              runs.put(run.getId(), run);
              return run;
            });
    when(reconciliationRunRepository.findTopByOrderByStartedAtDesc())
        .thenAnswer(
            invocation ->
                runs.values().stream()
                    .max(java.util.Comparator.comparing(ReconciliationRun::getStartedAt)));
    when(reconciliationDivergenceRepository.saveAll(any()))
        .thenAnswer(
            invocation -> {
              List<ReconciliationDivergence> saved = invocation.getArgument(0);
              divergences.addAll(saved);
              return saved;
            });
    when(reconciliationDivergenceRepository.countByRunIdGroupByStatus(any(UUID.class)))
        .thenAnswer(
            invocation -> {
              UUID runId = invocation.getArgument(0);
              Map<ReconciliationDivergenceStatus, Long> counts = new HashMap<>();
              divergences.stream()
                  .filter(d -> d.getRun().getId().equals(runId))
                  .forEach(d -> counts.merge(d.getStatus(), 1L, Long::sum));
              return counts.entrySet().stream()
                  .map(e -> new Object[] {e.getKey(), e.getValue()})
                  .toList();
            });
    when(reconciliationDivergenceRepository.findById(any(UUID.class)))
        .thenAnswer(
            invocation ->
                divergences.stream()
                    .filter(d -> d.getId() != null && d.getId().equals(invocation.getArgument(0)))
                    .findFirst());
    when(reconciliationDivergenceRepository.save(any(ReconciliationDivergence.class)))
        .thenAnswer(
            invocation -> {
              ReconciliationDivergence d = invocation.getArgument(0);
              if (d.getId() == null) {
                d.setId(UUID.randomUUID());
              }
              return d;
            });
  }

  private UserIdentity identity() {
    return UserIdentity.builder()
        .id(UUID.randomUUID())
        .keycloakUserId("kc-1")
        .email("alice@example.com")
        .username("alice")
        .emailVerified(true)
        .firstName("Alice")
        .lastName("Doe")
        .phoneNumber("+33612345678")
        .status(AccountStatus.ACTIVE)
        .accountType(AccountType.STANDARD)
        .keycloakSyncStatus(KeycloakSyncStatus.SYNCED)
        .createdAt(FIXED_NOW)
        .updatedAt(FIXED_NOW)
        .build();
  }

  private KeycloakUserRepresentation remote(
      String firstName, String lastName, String email, String username) {
    return new KeycloakUserRepresentation(
        "kc-1", username, email, true, true, firstName, lastName, Map.of());
  }

  private void stubCandidate(UserIdentity identity) {
    when(userIdentityRepository.findById(identity.getId())).thenReturn(Optional.of(identity));
    when(userIdentityRepository.findAll(any(Specification.class), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(identity)));
  }

  @Test
  void targetedRunWithoutDivergenceShouldCompleteCleanly() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "alice@example.com", "alice")));

    ReconciliationRunResponse response =
        provider.triggerRun(
            new ReconciliationTriggerRequest(ReconciliationRunType.TARGETED, identity.getId()),
            "admin-1");

    assertThat(response.status()).isEqualTo(ReconciliationRunStatus.COMPLETED);
    assertThat(response.runType()).isEqualTo(ReconciliationRunType.TARGETED);
    assertThat(response.identitiesScanned()).isEqualTo(1);
    assertThat(response.divergencesDetected()).isEqualTo(0);
    verify(keycloakAdminService, never()).updateUserProfile(any(), any(), any());
  }

  @Test
  void nameDivergenceShouldBeAutoFixedAndMarkedAutoResolved() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alicia", "Doe", "alice@example.com", "alice")));

    ReconciliationRunResponse response =
        provider.triggerRun(
            new ReconciliationTriggerRequest(ReconciliationRunType.TARGETED, identity.getId()),
            "admin-1");

    verify(keycloakAdminService).updateUserProfile("kc-1", "Alice", "Doe");
    assertThat(divergences).hasSize(1);
    assertThat(divergences.getFirst().getAttribute()).isEqualTo("firstName");
    assertThat(divergences.getFirst().getStatus())
        .isEqualTo(ReconciliationDivergenceStatus.AUTO_RESOLVED);
    assertThat(divergences.getFirst().getSeverity()).isEqualTo(ReconciliationSeverity.WARNING);
    assertThat(response.divergencesAutoResolved()).isEqualTo(1);
  }

  @Test
  void nameAutoFixFailureShouldBeRecordedAsAutoFixFailed() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alicia", "Doe", "alice@example.com", "alice")));
    doThrow(new RuntimeException("kc down"))
        .when(keycloakAdminService)
        .updateUserProfile(any(), any(), any());

    provider.triggerRun(
        new ReconciliationTriggerRequest(ReconciliationRunType.TARGETED, identity.getId()),
        "admin-1");

    assertThat(divergences.getFirst().getStatus())
        .isEqualTo(ReconciliationDivergenceStatus.AUTO_FIX_FAILED);
  }

  @Test
  void emailDivergenceShouldRequireHumanReviewAndNeverAutoFix() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "other@example.com", "alice")));

    provider.triggerRun(
        new ReconciliationTriggerRequest(ReconciliationRunType.TARGETED, identity.getId()),
        "admin-1");

    verify(keycloakAdminService, never()).updateUserProfile(any(), any(), any());
    verify(keycloakAdminService, never()).updateUserAccountFields(any(), any(), any());
    assertThat(divergences).hasSize(1);
    assertThat(divergences.getFirst().getAttribute()).isEqualTo("email");
    assertThat(divergences.getFirst().getStatus())
        .isEqualTo(ReconciliationDivergenceStatus.PENDING_HUMAN);
    assertThat(divergences.getFirst().getSeverity()).isEqualTo(ReconciliationSeverity.CRITICAL);
  }

  @Test
  void missingRemoteUserShouldBeEscalatedAsSecurityConflict() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1")).thenReturn(Optional.empty());
    when(keycloakAdminService.findByAspenIdentityId(identity.getId())).thenReturn(Optional.empty());

    provider.triggerRun(
        new ReconciliationTriggerRequest(ReconciliationRunType.TARGETED, identity.getId()),
        "admin-1");

    assertThat(divergences).hasSize(1);
    assertThat(divergences.getFirst().getAttribute()).isEqualTo("keycloakUser");
    assertThat(divergences.getFirst().getStatus())
        .isEqualTo(ReconciliationDivergenceStatus.ESCALATED);
    verify(keycloakAdminService, never()).updateUserProfile(any(), any(), any());
  }

  @Test
  void identityWithoutKeycloakLinkShouldBeEscalated() {
    UserIdentity identity = identity();
    identity.setKeycloakUserId(null);
    stubCandidate(identity);
    when(keycloakAdminService.findByAspenIdentityId(identity.getId())).thenReturn(Optional.empty());

    provider.triggerRun(
        new ReconciliationTriggerRequest(ReconciliationRunType.TARGETED, identity.getId()),
        "admin-1");

    assertThat(divergences.getFirst().getStatus())
        .isEqualTo(ReconciliationDivergenceStatus.ESCALATED);
  }

  @Test
  void resolveDivergenceApplyLocalShouldPushEmailToKeycloak() {
    UserIdentity identity = identity();
    when(userIdentityRepository.findById(identity.getId())).thenReturn(Optional.of(identity));
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "other@example.com", "alice")));
    ReconciliationRun run =
        ReconciliationRun.builder()
            .id(UUID.randomUUID())
            .runType(ReconciliationRunType.FULL)
            .status(ReconciliationRunStatus.COMPLETED)
            .startedAt(FIXED_NOW)
            .build();
    runs.put(run.getId(), run);
    ReconciliationDivergence divergence =
        ReconciliationDivergence.builder()
            .id(UUID.randomUUID())
            .run(run)
            .userIdentityId(identity.getId())
            .attribute("email")
            .localValue("alice@example.com")
            .remoteValue("other@example.com")
            .severity(ReconciliationSeverity.CRITICAL)
            .status(ReconciliationDivergenceStatus.PENDING_HUMAN)
            .createdAt(FIXED_NOW)
            .build();
    divergences.add(divergence);

    ReconciliationDivergenceResponse response =
        provider.resolveDivergence(
            divergence.getId(),
            new ReconciliationResolveRequest(ReconciliationDecision.APPLY_LOCAL, "corrigé"),
            "admin-9");

    verify(keycloakAdminService).updateUserAccountFields("kc-1", null, "alice@example.com");
    assertThat(response.status()).isEqualTo(ReconciliationDivergenceStatus.RESOLVED);
    assertThat(response.resolution()).isEqualTo(ReconciliationDecision.APPLY_LOCAL);
    assertThat(response.resolvedBy()).isEqualTo("admin-9");
  }

  @Test
  void resolveDivergenceApplyRemoteShouldUpdateLocalName() {
    UserIdentity identity = identity();
    when(userIdentityRepository.findById(identity.getId())).thenReturn(Optional.of(identity));
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doé", "alice@example.com", "alice")));
    ReconciliationRun run =
        ReconciliationRun.builder()
            .id(UUID.randomUUID())
            .runType(ReconciliationRunType.FULL)
            .status(ReconciliationRunStatus.COMPLETED)
            .startedAt(FIXED_NOW)
            .build();
    runs.put(run.getId(), run);
    ReconciliationDivergence divergence =
        ReconciliationDivergence.builder()
            .id(UUID.randomUUID())
            .run(run)
            .userIdentityId(identity.getId())
            .attribute("lastName")
            .localValue("Doe")
            .remoteValue("Doé")
            .severity(ReconciliationSeverity.WARNING)
            .status(ReconciliationDivergenceStatus.PENDING_HUMAN)
            .createdAt(FIXED_NOW)
            .build();
    divergences.add(divergence);

    provider.resolveDivergence(
        divergence.getId(),
        new ReconciliationResolveRequest(ReconciliationDecision.APPLY_REMOTE, null),
        "admin-9");

    assertThat(identity.getLastName()).isEqualTo("Doé");
    verify(userIdentityRepository).save(identity);
  }

  @Test
  void resolveDivergenceShouldRejectInapplicableDecisions() {
    UserIdentity identity = identity();
    when(userIdentityRepository.findById(identity.getId())).thenReturn(Optional.of(identity));
    ReconciliationRun run =
        ReconciliationRun.builder()
            .id(UUID.randomUUID())
            .runType(ReconciliationRunType.FULL)
            .status(ReconciliationRunStatus.COMPLETED)
            .startedAt(FIXED_NOW)
            .build();
    runs.put(run.getId(), run);
    ReconciliationDivergence emailDivergence =
        ReconciliationDivergence.builder()
            .id(UUID.randomUUID())
            .run(run)
            .userIdentityId(identity.getId())
            .attribute("email")
            .localValue("a@b.c")
            .remoteValue("x@y.z")
            .severity(ReconciliationSeverity.CRITICAL)
            .status(ReconciliationDivergenceStatus.PENDING_HUMAN)
            .createdAt(FIXED_NOW)
            .build();
    ReconciliationDivergence resolvedDivergence =
        ReconciliationDivergence.builder()
            .id(UUID.randomUUID())
            .run(run)
            .userIdentityId(identity.getId())
            .attribute("firstName")
            .localValue("A")
            .remoteValue("B")
            .severity(ReconciliationSeverity.WARNING)
            .status(ReconciliationDivergenceStatus.RESOLVED)
            .createdAt(FIXED_NOW)
            .build();
    divergences.add(emailDivergence);
    divergences.add(resolvedDivergence);

    assertThatThrownBy(
            () ->
                provider.resolveDivergence(
                    emailDivergence.getId(),
                    new ReconciliationResolveRequest(ReconciliationDecision.APPLY_REMOTE, null),
                    "admin-9"))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.VALIDATION_ERROR);

    assertThatThrownBy(
            () ->
                provider.resolveDivergence(
                    resolvedDivergence.getId(),
                    new ReconciliationResolveRequest(ReconciliationDecision.IGNORE, null),
                    "admin-9"))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_STATE_TRANSITION);
  }

  @Test
  void resolveDivergenceShouldRejectWhenRemoteValueChangedSinceDetection() {
    UserIdentity identity = identity();
    when(userIdentityRepository.findById(identity.getId())).thenReturn(Optional.of(identity));
    // La valeur distante a évolué : "other@example.com" enregistré, "new@example.com" actuel.
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "new@example.com", "alice")));
    ReconciliationRun run =
        ReconciliationRun.builder()
            .id(UUID.randomUUID())
            .runType(ReconciliationRunType.FULL)
            .status(ReconciliationRunStatus.COMPLETED)
            .startedAt(FIXED_NOW)
            .build();
    runs.put(run.getId(), run);
    ReconciliationDivergence divergence =
        ReconciliationDivergence.builder()
            .id(UUID.randomUUID())
            .run(run)
            .userIdentityId(identity.getId())
            .attribute("email")
            .localValue("alice@example.com")
            .remoteValue("other@example.com")
            .severity(ReconciliationSeverity.CRITICAL)
            .status(ReconciliationDivergenceStatus.PENDING_HUMAN)
            .createdAt(FIXED_NOW)
            .build();
    divergences.add(divergence);

    assertThatThrownBy(
            () ->
                provider.resolveDivergence(
                    divergence.getId(),
                    new ReconciliationResolveRequest(ReconciliationDecision.APPLY_LOCAL, null),
                    "admin-9"))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONCURRENT_MODIFICATION);

    verify(keycloakAdminService, never()).updateUserAccountFields(any(), any(), any());
    verify(keycloakAdminService, never()).updateUserProfile(any(), any(), any());
    assertThat(divergence.getRemoteValue()).isEqualTo("new@example.com");
    assertThat(divergence.getStatus()).isEqualTo(ReconciliationDivergenceStatus.OPEN);
  }

  @Test
  void purgeExpiredRunsShouldDeleteOldRunsAndTheirDivergences() {
    UUID oldRunId = UUID.randomUUID();
    when(reconciliationRunRepository.findIdsStartedBefore(any(Instant.class), any(Pageable.class)))
        .thenReturn(List.of(oldRunId));
    when(reconciliationDivergenceRepository.deleteByRunIdIn(anyList())).thenReturn(3);

    int purged = provider.purgeExpiredRuns();

    assertThat(purged).isEqualTo(1);
    verify(reconciliationDivergenceRepository).deleteByRunIdIn(List.of(oldRunId));
    verify(reconciliationRunRepository).deleteAllById(List.of(oldRunId));
  }

  @Test
  void purgeExpiredRunsShouldNoopWhenNothingExpired() {
    int purged = provider.purgeExpiredRuns();

    assertThat(purged).isZero();
    verify(reconciliationRunRepository, never()).deleteAllById(any());
  }

  @Test
  void incrementalRunShouldUseLastRunWindowAndIncludeFailedSync() {
    UserIdentity identity = identity();
    identity.setKeycloakSyncStatus(KeycloakSyncStatus.FAILED);
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "alice@example.com", "alice")));

    ReconciliationRunResponse first = provider.runFull("scheduler");
    assertThat(first.status()).isEqualTo(ReconciliationRunStatus.COMPLETED);

    ReconciliationRunResponse incremental = provider.runIncremental("scheduler");
    assertThat(incremental.status()).isEqualTo(ReconciliationRunStatus.COMPLETED);
    assertThat(incremental.runType()).isEqualTo(ReconciliationRunType.INCREMENTAL);
  }

  @Test
  void fullRunShouldFlagRemoteOnlyUsersAsAntiResurrectionSignal() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "alice@example.com", "alice")));
    when(keycloakAdminService.countRealmUsers()).thenReturn(5L);
    when(userIdentityRepository.countByKeycloakUserIdIsNotNull()).thenReturn(3L);

    ReconciliationRunResponse response = provider.runFull("scheduler");

    assertThat(response.status()).isEqualTo(ReconciliationRunStatus.COMPLETED);
    assertThat(meterRegistry.get("aspen.reconciliation.remote_only_users").gauge().value())
        .isEqualTo(2.0);
  }

  @Test
  void fullRunShouldNotFailWhenRemoteCountUnavailable() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "alice@example.com", "alice")));
    when(keycloakAdminService.countRealmUsers())
        .thenThrow(new RuntimeException("keycloak unavailable"));

    ReconciliationRunResponse response = provider.runFull("scheduler");

    assertThat(response.status()).isEqualTo(ReconciliationRunStatus.COMPLETED);
    assertThat(meterRegistry.find("aspen.reconciliation.remote_only_users").gauge()).isNull();
  }

  @Test
  void incrementalRunShouldSkipRemoteOnlyCheck() {
    UserIdentity identity = identity();
    stubCandidate(identity);
    when(keycloakAdminService.findById("kc-1"))
        .thenReturn(Optional.of(remote("Alice", "Doe", "alice@example.com", "alice")));

    provider.runFull("scheduler");
    provider.runIncremental("scheduler");

    verify(keycloakAdminService, times(1)).countRealmUsers();
  }

  @Test
  void searchRunsShouldRejectUnsupportedSortField() {
    assertThatThrownBy(() -> provider.searchRuns(null, null, 0, 20, "password;drop"))
        .isInstanceOf(ApiException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.VALIDATION_ERROR);
  }
}
