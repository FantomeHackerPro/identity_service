package fr.ece.identity_service.identity.services.providers;

import fr.ece.identity_service.audit.dtos.request.AuditRecordCommand;
import fr.ece.identity_service.audit.services.AuditService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.identity.ContactNormalizer;
import fr.ece.identity_service.configs.properties.AspenReconciliationProperties;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AuditActorType;
import fr.ece.identity_service.enums.KeycloakSyncStatus;
import fr.ece.identity_service.enums.ReconciliationDecision;
import fr.ece.identity_service.enums.ReconciliationDivergenceStatus;
import fr.ece.identity_service.enums.ReconciliationPolicy;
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
import fr.ece.identity_service.identity.services.ReconciliationService;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.criteria.Predicate;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Moteur de réconciliation Identity ↔ Keycloak ({@code ASP-ID-INC-11-001..014}, {@code LOT-ID-11}).
 *
 * <p>Comparaison limitée aux attributs du catalogue {@code user_identity} dont la politique de
 * réplication est active ({@code REPLICATE_ON_PROVISIONING}/{@code REPLICATE_ON_WRITE}) — {@code
 * ASP-ID-INC-11-004} : seuls les attributs répliqués sont comparés, selon leur source d'autorité
 * {@code IDENTITY_DB}. Les appels Keycloak sont toujours exécutés hors transaction ({@code
 * AGENTS.md} §5) : sélection en transaction courte, analyse réseau sans transaction, persistance
 * des divergences en transaction courte.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReconciliationServiceProvider implements ReconciliationService {

  private static final int MAX_PAGE_SIZE = 100;

  /** Verrou advisory session pour les exécutions planifiées ({@code ASP-ID-INC-20-047}). */
  private static final long RECONCILIATION_SCHEDULE_LOCK_KEY = 700_007L;

  private static final Set<String> RUN_SORT_FIELDS = Set.of("startedAt", "runType", "status");
  private static final Set<String> DIVERGENCE_SORT_FIELDS =
      Set.of("createdAt", "severity", "status", "attribute");
  private static final Set<ReconciliationDivergenceStatus> RESOLVABLE_STATUSES =
      Set.of(
          ReconciliationDivergenceStatus.OPEN,
          ReconciliationDivergenceStatus.PENDING_HUMAN,
          ReconciliationDivergenceStatus.ESCALATED,
          ReconciliationDivergenceStatus.AUTO_FIX_FAILED,
          ReconciliationDivergenceStatus.BLOCKED);

  /** Attribut répliqué comparable entre Identity DB et la réplique Keycloak. */
  private record ComparableAttribute(
      String name,
      Function<UserIdentity, String> localValue,
      Function<KeycloakUserRepresentation, String> remoteValue,
      ReconciliationSeverity severity,
      ReconciliationPolicy policy) {}

  private static final List<ComparableAttribute> COMPARABLE_ATTRIBUTES =
      List.of(
          new ComparableAttribute(
              "firstName",
              UserIdentity::getFirstName,
              KeycloakUserRepresentation::firstName,
              ReconciliationSeverity.WARNING,
              ReconciliationPolicy.AUTO_FIX_LOCAL),
          new ComparableAttribute(
              "lastName",
              UserIdentity::getLastName,
              KeycloakUserRepresentation::lastName,
              ReconciliationSeverity.WARNING,
              ReconciliationPolicy.AUTO_FIX_LOCAL),
          new ComparableAttribute(
              "email",
              UserIdentity::getEmail,
              KeycloakUserRepresentation::email,
              ReconciliationSeverity.CRITICAL,
              ReconciliationPolicy.HUMAN_REVIEW),
          new ComparableAttribute(
              "username",
              UserIdentity::getUsername,
              KeycloakUserRepresentation::username,
              ReconciliationSeverity.CRITICAL,
              ReconciliationPolicy.HUMAN_REVIEW));

  private record PlannedDivergence(
      String attribute,
      String localValue,
      String remoteValue,
      ReconciliationSeverity severity,
      ReconciliationPolicy policy,
      ReconciliationDivergenceStatus status) {}

  private record IdentityDiff(UUID identityId, List<PlannedDivergence> divergences) {}

  private final ReconciliationRunRepository reconciliationRunRepository;
  private final ReconciliationDivergenceRepository reconciliationDivergenceRepository;
  private final UserIdentityRepository userIdentityRepository;
  private final ReconciliationMapper reconciliationMapper;
  private final KeycloakAdminService keycloakAdminService;
  private final AuditService auditService;
  private final Clock clock;
  private final TransactionTemplate transactionTemplate;
  private final JdbcTemplate jdbcTemplate;
  private final MeterRegistry meterRegistry;
  private final AspenReconciliationProperties reconciliationProperties;

  // ------------------------------------------------------------------
  // Exécutions
  // ------------------------------------------------------------------

  @Override
  public ReconciliationRunResponse triggerRun(ReconciliationTriggerRequest request, String actor) {
    return executeRun(request.runType(), request.identityId(), actor);
  }

  @Override
  public ReconciliationRunResponse runIncremental(String actor) {
    return executeRun(ReconciliationRunType.INCREMENTAL, null, actor);
  }

  @Override
  public ReconciliationRunResponse runFull(String actor) {
    return executeRun(ReconciliationRunType.FULL, null, actor);
  }

  @Scheduled(
      fixedDelayString = "${aspen.reconciliation.incremental-interval:PT15M}",
      initialDelayString = "PT2M")
  public void scheduledIncremental() {
    if (reconciliationProperties.schedulingEnabled()) {
      executeWithAdvisoryLock(() -> runIncremental("scheduler"));
    }
  }

  @Scheduled(
      fixedDelayString = "${aspen.reconciliation.full-interval:P1D}",
      initialDelayString = "PT10M")
  public void scheduledFull() {
    if (reconciliationProperties.schedulingEnabled()) {
      executeWithAdvisoryLock(() -> runFull("scheduler"));
    }
  }

  private static final int PURGE_BATCH_SIZE = 500;

  @Scheduled(
      fixedDelayString = "${aspen.reconciliation.retention-purge-interval:P1D}",
      initialDelayString = "PT30M")
  public void scheduledRetentionPurge() {
    if (reconciliationProperties.schedulingEnabled()) {
      executeWithAdvisoryLock(this::purgeExpiredRuns);
    }
  }

  /**
   * Exécute une tâche planifiée sous verrou advisory session PostgreSQL ({@code
   * pg_try_advisory_lock} / {@code pg_advisory_unlock}) — garantit qu'une seule instance
   * applicative exécute le run à la fois ({@code ASP-ID-INC-20-047}). Si le verrou est déjà détenu,
   * la tâche est ignorée (le prochain passage planifié réessaiera).
   */
  private void executeWithAdvisoryLock(Runnable task) {
    Boolean executed =
        jdbcTemplate.execute(
            (ConnectionCallback<Boolean>)
                connection -> {
                  if (!tryAdvisoryLock(connection)) {
                    return false;
                  }
                  try {
                    task.run();
                    return true;
                  } finally {
                    unlockAdvisoryLock(connection);
                  }
                });
    if (Boolean.FALSE.equals(executed)) {
      log.debug(
          "Scheduled reconciliation task skipped: advisory lock {} already held",
          RECONCILIATION_SCHEDULE_LOCK_KEY);
    }
  }

  private static boolean tryAdvisoryLock(java.sql.Connection connection) throws SQLException {
    try (PreparedStatement stmt = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
      stmt.setLong(1, RECONCILIATION_SCHEDULE_LOCK_KEY);
      try (ResultSet rs = stmt.executeQuery()) {
        return rs.next() && rs.getBoolean(1);
      }
    }
  }

  private static void unlockAdvisoryLock(java.sql.Connection connection) {
    try (PreparedStatement stmt = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
      stmt.setLong(1, RECONCILIATION_SCHEDULE_LOCK_KEY);
      stmt.execute();
    } catch (SQLException ex) {
      log.warn(
          "Failed to release PostgreSQL advisory lock {}", RECONCILIATION_SCHEDULE_LOCK_KEY, ex);
    }
  }

  /**
   * Purge les exécutions (et leurs divergences, FK {@code ON DELETE CASCADE} + suppression
   * explicite) plus anciennes que {@code aspen.reconciliation.retention} — lot borné par exécution
   * ({@code ASP-ID-INC-11-014}, EXTEND).
   */
  @Override
  @Transactional
  public int purgeExpiredRuns() {
    Instant cutoff = Instant.now(clock).minus(reconciliationProperties.retention());
    List<UUID> runIds =
        reconciliationRunRepository.findIdsStartedBefore(
            cutoff, PageRequest.of(0, PURGE_BATCH_SIZE));
    if (runIds.isEmpty()) {
      return 0;
    }
    reconciliationDivergenceRepository.deleteByRunIdIn(runIds);
    reconciliationRunRepository.deleteAllById(runIds);
    meterRegistry.counter("aspen.reconciliation.purged_runs").increment(runIds.size());
    log.info("Purged {} reconciliation runs older than {}", runIds.size(), cutoff);
    return runIds.size();
  }

  private ReconciliationRunResponse executeRun(
      ReconciliationRunType type, UUID targetIdentityId, String actor) {
    RunPreparation preparation =
        transactionTemplate.execute(status -> prepareRun(type, targetIdentityId, actor));
    if (preparation == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Reconciliation run produced no result");
    }
    UUID runId = preparation.runId();
    int scanned = 0;
    try {
      for (UUID identityId : preparation.candidateIds()) {
        IdentityDiff diff = analyzeIdentity(identityId);
        if (diff != null) {
          scanned++;
          transactionTemplate.executeWithoutResult(status -> persistIdentityDiff(runId, diff));
        }
      }
      final int scannedCount = scanned;
      Integer remoteOnlyUsers = type == ReconciliationRunType.FULL ? detectRemoteOnlyUsers() : null;
      ReconciliationRun completed =
          transactionTemplate.execute(status -> completeRun(runId, scannedCount));
      ReconciliationRunResponse response = reconciliationMapper.toRunResponse(completed);
      meterRegistry.counter("aspen.reconciliation.runs", "result", "completed").increment();
      Map<String, Object> runMetadata = new java.util.HashMap<>();
      runMetadata.put("runType", type.name());
      runMetadata.put("identitiesScanned", preparation.candidateIds().size());
      if (remoteOnlyUsers != null) {
        runMetadata.put("remoteOnlyUsers", remoteOnlyUsers);
      }
      auditService.recordSuccess(
          new AuditRecordCommand(
              actor,
              "scheduler".equals(actor) ? AuditActorType.SYSTEM : AuditActorType.USER,
              "RECONCILIATION_RUN",
              "RECONCILIATION_RUN",
              runId.toString(),
              "Reconciliation run completed",
              null,
              runMetadata,
              null));
      return response;
    } catch (RuntimeException ex) {
      log.warn("Reconciliation run {} failed: {}", runId, ex.getMessage());
      transactionTemplate.executeWithoutResult(status -> failRun(runId, ex.getMessage()));
      meterRegistry.counter("aspen.reconciliation.runs", "result", "failed").increment();
      auditService.recordFailure(
          new AuditRecordCommand(
              actor,
              "scheduler".equals(actor) ? AuditActorType.SYSTEM : AuditActorType.USER,
              "RECONCILIATION_RUN",
              "RECONCILIATION_RUN",
              runId.toString(),
              "Reconciliation run failed",
              null,
              Map.of("error", String.valueOf(ex.getMessage())),
              null));
      return transactionTemplate.execute(status -> runResponse(runId));
    }
  }

  private record RunPreparation(UUID runId, List<UUID> candidateIds) {}

  private RunPreparation prepareRun(
      ReconciliationRunType type, UUID targetIdentityId, String actor) {
    Instant now = Instant.now(clock);
    ReconciliationRun run =
        reconciliationRunRepository.saveAndFlush(
            ReconciliationRun.builder()
                .runType(type)
                .status(ReconciliationRunStatus.RUNNING)
                .triggeredBy(actor)
                .windowStart(now)
                .windowEnd(now)
                .startedAt(now)
                .build());
    return new RunPreparation(run.getId(), selectCandidateIds(type, targetIdentityId, now));
  }

  private List<UUID> selectCandidateIds(
      ReconciliationRunType type, UUID targetIdentityId, Instant now) {
    int batch = reconciliationProperties.batchSize();
    return switch (type) {
      case TARGETED -> {
        if (targetIdentityId == null
            || userIdentityRepository.findById(targetIdentityId).isEmpty()) {
          throw new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found");
        }
        yield List.of(targetIdentityId);
      }
      case INCREMENTAL -> {
        Instant since =
            reconciliationRunRepository
                .findTopByOrderByStartedAtDesc()
                .map(ReconciliationRun::getStartedAt)
                .orElse(Instant.EPOCH);
        Specification<UserIdentity> spec =
            (root, query, cb) ->
                cb.and(
                    cb.isNull(root.get("deletedAt")),
                    cb.or(
                        cb.greaterThan(root.get("updatedAt"), since),
                        cb.equal(root.get("keycloakSyncStatus"), KeycloakSyncStatus.FAILED)));
        yield userIdentityRepository
            .findAll(spec, PageRequest.of(0, batch, Sort.by("updatedAt").ascending()))
            .stream()
            .map(UserIdentity::getId)
            .toList();
      }
      case FULL -> {
        Specification<UserIdentity> spec = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        yield userIdentityRepository
            .findAll(spec, PageRequest.of(0, batch, Sort.by("updatedAt").ascending()))
            .stream()
            .map(UserIdentity::getId)
            .toList();
      }
    };
  }

  /**
   * Analyse une identité hors transaction : lecture locale, appel Keycloak, calcul des divergences
   * et application des corrections automatiques autorisées.
   */
  private IdentityDiff analyzeIdentity(UUID identityId) {
    Optional<UserIdentity> identityOpt = userIdentityRepository.findById(identityId);
    if (identityOpt.isEmpty()
        || identityOpt.get().getDeletedAt() != null
        || identityOpt.get().getAnonymizedAt() != null) {
      return null;
    }
    UserIdentity identity = identityOpt.get();
    List<PlannedDivergence> divergences = new ArrayList<>();

    KeycloakUserRepresentation remote = resolveRemoteUser(identity);
    if (identity.getKeycloakUserId() == null) {
      divergences.add(linkDivergence(null, remote != null ? remote.id() : null));
    } else if (remote == null) {
      divergences.add(linkDivergence(identity.getKeycloakUserId(), null));
    } else {
      for (ComparableAttribute attr : COMPARABLE_ATTRIBUTES) {
        String local = normalizeForCompare(attr.name(), attr.localValue().apply(identity));
        String remoteValue = normalizeForCompare(attr.name(), attr.remoteValue().apply(remote));
        if (!Objects.equals(local, remoteValue)) {
          divergences.add(
              new PlannedDivergence(
                  attr.name(),
                  local,
                  remoteValue,
                  attr.severity(),
                  attr.policy(),
                  initialStatus(attr.policy())));
        }
      }
    }

    if (divergences.isEmpty()) {
      return new IdentityDiff(identityId, List.of());
    }
    applyAutomaticFixes(identity, remote, divergences);
    return new IdentityDiff(identityId, divergences);
  }

  private KeycloakUserRepresentation resolveRemoteUser(UserIdentity identity) {
    if (identity.getKeycloakUserId() != null) {
      Optional<KeycloakUserRepresentation> byId =
          keycloakAdminService.findById(identity.getKeycloakUserId());
      if (byId.isPresent()) {
        return byId.get();
      }
    }
    return keycloakAdminService.findByAspenIdentityId(identity.getId()).orElse(null);
  }

  private PlannedDivergence linkDivergence(String local, String remote) {
    return new PlannedDivergence(
        "keycloakUser",
        local,
        remote,
        ReconciliationSeverity.CRITICAL,
        ReconciliationPolicy.ESCALATE_SECURITY,
        ReconciliationDivergenceStatus.ESCALATED);
  }

  private ReconciliationDivergenceStatus initialStatus(ReconciliationPolicy policy) {
    return switch (policy) {
      case AUTO_FIX_LOCAL -> ReconciliationDivergenceStatus.AUTO_RESOLVED;
      case HUMAN_REVIEW -> ReconciliationDivergenceStatus.PENDING_HUMAN;
      case ESCALATE_SECURITY -> ReconciliationDivergenceStatus.ESCALATED;
      case BLOCK_AUTO_FIX -> ReconciliationDivergenceStatus.BLOCKED;
    };
  }

  /**
   * Applique les corrections automatiques autorisées ({@code 11-007}) hors transaction : seul
   * {@code AUTO_FIX_LOCAL} (noms {@code REPLICATE_ON_WRITE}) est corrigé ; les attributs {@code
   * HUMAN_REVIEW} (email/username) ne sont jamais modifiés automatiquement ({@code 11-008/010}).
   */
  private void applyAutomaticFixes(
      UserIdentity identity,
      KeycloakUserRepresentation remote,
      List<PlannedDivergence> divergences) {
    boolean namesFixable =
        remote != null
            && identity.getKeycloakUserId() != null
            && divergences.stream()
                .anyMatch(
                    d ->
                        d.policy() == ReconciliationPolicy.AUTO_FIX_LOCAL
                            && (d.attribute().equals("firstName")
                                || d.attribute().equals("lastName")));
    if (!namesFixable) {
      return;
    }
    boolean namesOk;
    try {
      keycloakAdminService.updateUserProfile(
          identity.getKeycloakUserId(), identity.getFirstName(), identity.getLastName());
      namesOk = true;
    } catch (RuntimeException ex) {
      namesOk = false;
      log.warn(
          "Reconciliation auto-fix Keycloak failed for identityId={}: {}",
          identity.getId(),
          ex.getMessage());
    }
    meterRegistry
        .counter(
            "aspen.reconciliation.auto_fixes",
            "attribute",
            "firstName,lastName",
            "result",
            namesOk ? "applied" : "failed")
        .increment();
    for (int i = 0; i < divergences.size(); i++) {
      PlannedDivergence d = divergences.get(i);
      if (d.policy() == ReconciliationPolicy.AUTO_FIX_LOCAL
          && (d.attribute().equals("firstName") || d.attribute().equals("lastName"))) {
        divergences.set(
            i,
            new PlannedDivergence(
                d.attribute(),
                d.localValue(),
                d.remoteValue(),
                d.severity(),
                d.policy(),
                namesOk
                    ? ReconciliationDivergenceStatus.AUTO_RESOLVED
                    : ReconciliationDivergenceStatus.AUTO_FIX_FAILED));
      }
    }
  }

  private void persistIdentityDiff(UUID runId, IdentityDiff diff) {
    ReconciliationRun run = reconciliationRunRepository.getReferenceById(runId);
    List<ReconciliationDivergence> entities = new ArrayList<>();
    for (PlannedDivergence d : diff.divergences()) {
      entities.add(
          ReconciliationDivergence.builder()
              .run(run)
              .userIdentityId(diff.identityId())
              .attribute(d.attribute())
              .localValue(d.localValue())
              .remoteValue(d.remoteValue())
              .severity(d.severity())
              .policy(d.policy())
              .status(d.status())
              .createdAt(Instant.now(clock))
              .build());
    }
    reconciliationDivergenceRepository.saveAll(entities);
  }

  private String normalizeForCompare(String attribute, String value) {
    if (value == null) {
      return null;
    }
    String normalized = value.strip();
    if (normalized.isEmpty()) {
      return null;
    }
    return switch (attribute) {
      case "email" -> normalized.toLowerCase(java.util.Locale.ROOT);
      case "firstName", "lastName" -> ContactNormalizer.normalizePersonName(normalized);
      default -> normalized;
    };
  }

  /**
   * Anti-résurrection ({@code ASP-ID-INC-20-054}) : compare le nombre d'utilisateurs Keycloak du
   * realm au nombre d'identités locales liées. Un excédent distant signale des comptes
   * potentiellement recréés ou orphelins (ex. restauration partielle, provisionnement manuel) —
   * signalé en métrique/audit pour revue humaine, jamais d'action automatique sur Keycloak.
   *
   * @return l'écart {@code max(remote - local, 0)}, ou {@code null} si le comptage distant est
   *     indisponible (le run n'est pas en échec pour autant).
   */
  private Integer detectRemoteOnlyUsers() {
    try {
      long remoteCount = keycloakAdminService.countRealmUsers();
      long localLinked = userIdentityRepository.countByKeycloakUserIdIsNotNull();
      long orphaned = Math.max(remoteCount - localLinked, 0L);
      if (orphaned > 0) {
        meterRegistry.gauge("aspen.reconciliation.remote_only_users", (double) orphaned);
        log.warn(
            "Reconciliation anti-resurrection: {} remote-only Keycloak user(s) detected "
                + "(remote={}, localLinked={}) — human review required",
            orphaned,
            remoteCount,
            localLinked);
      }
      return (int) orphaned;
    } catch (RuntimeException ex) {
      log.warn(
          "Remote user count unavailable, skipping anti-resurrection check: {}", ex.getMessage());
      return null;
    }
  }

  private ReconciliationRun completeRun(UUID runId, int scanned) {
    ReconciliationRun run = findRunOrThrow(runId);
    run.setIdentitiesScanned(scanned);
    Map<ReconciliationDivergenceStatus, Long> counts = countDivergencesByStatus(runId);
    run.setDivergencesDetected((int) counts.values().stream().mapToLong(Long::longValue).sum());
    run.setDivergencesAutoResolved(
        counts.getOrDefault(ReconciliationDivergenceStatus.AUTO_RESOLVED, 0L).intValue());
    run.setDivergencesPendingHuman(
        counts.getOrDefault(ReconciliationDivergenceStatus.PENDING_HUMAN, 0L).intValue());
    run.setDivergencesEscalated(
        counts.getOrDefault(ReconciliationDivergenceStatus.ESCALATED, 0L).intValue());
    run.setDivergencesBlocked(
        counts.getOrDefault(ReconciliationDivergenceStatus.BLOCKED, 0L).intValue());
    run.setStatus(ReconciliationRunStatus.COMPLETED);
    run.setCompletedAt(Instant.now(clock));
    return reconciliationRunRepository.save(run);
  }

  private Map<ReconciliationDivergenceStatus, Long> countDivergencesByStatus(UUID runId) {
    Map<ReconciliationDivergenceStatus, Long> counts =
        new java.util.EnumMap<>(ReconciliationDivergenceStatus.class);
    for (Object[] row : reconciliationDivergenceRepository.countByRunIdGroupByStatus(runId)) {
      counts.put((ReconciliationDivergenceStatus) row[0], (Long) row[1]);
    }
    return counts;
  }

  private void failRun(UUID runId, String message) {
    ReconciliationRun run = findRunOrDefault(runId);
    if (run == null || run.getStatus() != ReconciliationRunStatus.RUNNING) {
      return;
    }
    run.setStatus(ReconciliationRunStatus.FAILED);
    run.setErrorMessage(
        message != null && message.length() > 2000 ? message.substring(0, 2000) : message);
    run.setCompletedAt(Instant.now(clock));
    reconciliationRunRepository.save(run);
  }

  private ReconciliationRun findRunOrThrow(UUID runId) {
    return reconciliationRunRepository
        .findById(runId)
        .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Run not found"));
  }

  private ReconciliationRun findRunOrDefault(UUID runId) {
    return reconciliationRunRepository.findById(runId).orElse(null);
  }

  // ------------------------------------------------------------------
  // Consultation
  // ------------------------------------------------------------------

  @Override
  @Transactional(readOnly = true)
  public PageResponse<ReconciliationRunResponse> searchRuns(
      String type, String status, int page, int size, String sort) {
    Specification<ReconciliationRun> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (type != null && !type.isBlank()) {
            predicates.add(
                cb.equal(root.get("runType"), parseEnum(ReconciliationRunType.class, type)));
          }
          if (status != null && !status.isBlank()) {
            predicates.add(
                cb.equal(root.get("status"), parseEnum(ReconciliationRunStatus.class, status)));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };
    Sort sortObj = parseSort(sort, RUN_SORT_FIELDS, "startedAt,desc");
    int safePage = Math.max(0, page);
    int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
    Page<ReconciliationRun> result =
        reconciliationRunRepository.findAll(spec, PageRequest.of(safePage, safeSize, sortObj));
    return PageResponse.from(result.map(reconciliationMapper::toRunResponse));
  }

  @Override
  @Transactional(readOnly = true)
  public ReconciliationRunResponse getRun(UUID runId) {
    return reconciliationMapper.toRunResponse(findRunOrThrow(runId));
  }

  @Override
  @Transactional(readOnly = true)
  public PageResponse<ReconciliationDivergenceResponse> searchDivergences(
      UUID runId, String status, int page, int size, String sort) {
    Specification<ReconciliationDivergence> spec =
        (root, query, cb) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (runId != null) {
            predicates.add(cb.equal(root.get("run").get("id"), runId));
          }
          if (status != null && !status.isBlank()) {
            predicates.add(
                cb.equal(
                    root.get("status"), parseEnum(ReconciliationDivergenceStatus.class, status)));
          }
          return cb.and(predicates.toArray(Predicate[]::new));
        };
    Sort sortObj = parseSort(sort, DIVERGENCE_SORT_FIELDS, "createdAt,desc");
    int safePage = Math.max(0, page);
    int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
    Page<ReconciliationDivergence> result =
        reconciliationDivergenceRepository.findAll(
            spec, PageRequest.of(safePage, safeSize, sortObj));
    return PageResponse.from(result.map(reconciliationMapper::toDivergenceResponse));
  }

  @Override
  @Transactional(readOnly = true)
  public ReconciliationDivergenceResponse getDivergence(UUID divergenceId) {
    return reconciliationMapper.toDivergenceResponse(findDivergenceOrThrow(divergenceId));
  }

  private ReconciliationDivergence findDivergenceOrThrow(UUID divergenceId) {
    return reconciliationDivergenceRepository
        .findById(divergenceId)
        .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Divergence not found"));
  }

  // ------------------------------------------------------------------
  // Résolution humaine
  // ------------------------------------------------------------------

  @Override
  public ReconciliationDivergenceResponse resolveDivergence(
      UUID divergenceId, ReconciliationResolveRequest request, String actor) {
    ResolutionPlan plan =
        transactionTemplate.execute(status -> prepareResolution(divergenceId, request, actor));
    if (plan == null) {
      throw new ApiException(ErrorCode.INTERNAL_ERROR, "Resolution produced no result");
    }
    if (request.decision() != ReconciliationDecision.IGNORE) {
      ensureResolutionNotStale(plan);
    }
    if (request.decision() == ReconciliationDecision.APPLY_LOCAL) {
      applyLocalToKeycloak(plan);
    }
    if (request.decision() == ReconciliationDecision.APPLY_REMOTE) {
      applyRemoteToIdentity(plan);
    }
    ReconciliationDivergence resolved =
        transactionTemplate.execute(status -> markResolved(plan, request));
    auditService.recordSuccess(
        new AuditRecordCommand(
            actor,
            AuditActorType.USER,
            "RECONCILIATION_DIVERGENCE_RESOLVE",
            "RECONCILIATION_DIVERGENCE",
            divergenceId.toString(),
            "Divergence resolved: " + request.decision(),
            null,
            Map.of(
                "attribute", plan.divergence().getAttribute(),
                "decision", request.decision().name()),
            null));
    return reconciliationMapper.toDivergenceResponse(resolved);
  }

  private record ResolutionPlan(
      ReconciliationDivergence divergence,
      UserIdentity identity,
      ReconciliationDecision decision,
      String actor) {}

  private ResolutionPlan prepareResolution(
      UUID divergenceId, ReconciliationResolveRequest request, String actor) {
    ReconciliationDivergence divergence = findDivergenceOrThrow(divergenceId);
    if (!RESOLVABLE_STATUSES.contains(divergence.getStatus())) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Divergence is not resolvable in status " + divergence.getStatus());
    }
    if (request.decision() == ReconciliationDecision.APPLY_REMOTE
        && !(divergence.getAttribute().equals("firstName")
            || divergence.getAttribute().equals("lastName"))) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          "APPLY_REMOTE is only supported for firstName/lastName, not "
              + divergence.getAttribute());
    }
    UserIdentity identity =
        userIdentityRepository
            .findById(divergence.getUserIdentityId())
            .orElseThrow(
                () -> new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"));
    return new ResolutionPlan(divergence, identity, request.decision(), actor);
  }

  /**
   * Garde d'obsolescence ({@code RG-ID-INC-11-006}) : avant toute correction, la valeur distante
   * est relue chez Keycloak ; si elle a changé depuis la détection, la divergence est rafraîchie
   * ({@code remote_value} + statut {@code OPEN}) et la résolution est rejetée en {@code 409}.
   */
  private void ensureResolutionNotStale(ResolutionPlan plan) {
    ReconciliationDivergence divergence = plan.divergence();
    ComparableAttribute comparable =
        COMPARABLE_ATTRIBUTES.stream()
            .filter(attr -> attr.name().equals(divergence.getAttribute()))
            .findFirst()
            .orElse(null);
    if (comparable == null || plan.identity().getKeycloakUserId() == null) {
      return;
    }
    KeycloakUserRepresentation remote =
        keycloakAdminService.findById(plan.identity().getKeycloakUserId()).orElse(null);
    String currentRemote =
        remote == null
            ? null
            : normalizeForCompare(
                divergence.getAttribute(), comparable.remoteValue().apply(remote));
    String recordedRemote =
        normalizeForCompare(divergence.getAttribute(), divergence.getRemoteValue());
    if (Objects.equals(currentRemote, recordedRemote)) {
      return;
    }
    transactionTemplate.executeWithoutResult(
        status -> {
          ReconciliationDivergence fresh = findDivergenceOrThrow(divergence.getId());
          if (RESOLVABLE_STATUSES.contains(fresh.getStatus())) {
            fresh.setRemoteValue(currentRemote);
            fresh.setStatus(ReconciliationDivergenceStatus.OPEN);
            reconciliationDivergenceRepository.save(fresh);
          }
        });
    throw new ApiException(
        ErrorCode.CONCURRENT_MODIFICATION,
        "Remote value changed since detection; divergence refreshed, resolution rejected");
  }

  /** Pousse la valeur locale (source d'autorité) vers Keycloak — hors transaction. */
  private void applyLocalToKeycloak(ResolutionPlan plan) {
    ReconciliationDivergence divergence = plan.divergence();
    if ("keycloakUser".equals(divergence.getAttribute())) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, "APPLY_LOCAL is not supported for link divergences");
    }
    String kcUserId = plan.identity().getKeycloakUserId();
    if (kcUserId == null) {
      throw new ApiException(
          ErrorCode.INVALID_STATE_TRANSITION,
          "Identity has no Keycloak link to apply the correction");
    }
    switch (divergence.getAttribute()) {
      case "firstName", "lastName" ->
          keycloakAdminService.updateUserProfile(
              kcUserId,
              "firstName".equals(divergence.getAttribute()) ? divergence.getLocalValue() : null,
              "lastName".equals(divergence.getAttribute()) ? divergence.getLocalValue() : null);
      case "email" ->
          keycloakAdminService.updateUserAccountFields(kcUserId, null, divergence.getLocalValue());
      case "username" ->
          keycloakAdminService.updateUserAccountFields(kcUserId, divergence.getLocalValue(), null);
      default ->
          throw new ApiException(
              ErrorCode.VALIDATION_ERROR, "Unsupported attribute: " + divergence.getAttribute());
    }
  }

  /** Rapatrie la valeur Keycloak vers l'identité locale — noms uniquement, en transaction. */
  private void applyRemoteToIdentity(ResolutionPlan plan) {
    transactionTemplate.executeWithoutResult(
        status -> {
          ReconciliationDivergence divergence = plan.divergence();
          UserIdentity identity =
              userIdentityRepository
                  .findById(divergence.getUserIdentityId())
                  .orElseThrow(
                      () -> new ApiException(ErrorCode.IDENTITY_NOT_FOUND, "Identity not found"));
          String value =
              ContactNormalizer.normalizePersonName(
                  divergence.getRemoteValue() != null ? divergence.getRemoteValue() : "");
          if ("firstName".equals(divergence.getAttribute())) {
            identity.setFirstName(value);
          } else {
            identity.setLastName(value);
          }
          identity.setUpdatedAt(Instant.now(clock));
          userIdentityRepository.save(identity);
        });
  }

  private ReconciliationDivergence markResolved(
      ResolutionPlan plan, ReconciliationResolveRequest request) {
    return transactionTemplate.execute(
        status -> {
          ReconciliationDivergence divergence = findDivergenceOrThrow(plan.divergence().getId());
          divergence.setStatus(ReconciliationDivergenceStatus.RESOLVED);
          divergence.setResolution(request.decision());
          divergence.setResolutionNote(request.note());
          divergence.setResolvedBy(plan.actor());
          divergence.setResolvedAt(Instant.now(clock));
          return reconciliationDivergenceRepository.save(divergence);
        });
  }

  // ------------------------------------------------------------------
  // Helpers
  // ------------------------------------------------------------------

  private ReconciliationRunResponse runResponse(UUID runId) {
    return reconciliationMapper.toRunResponse(findRunOrThrow(runId));
  }

  private static Sort parseSort(String sortParam, Set<String> allowed, String defaultSort) {
    String[] parts =
        (sortParam == null || sortParam.isBlank() ? defaultSort : sortParam).split(",");
    String field = parts[0].strip();
    if (!allowed.contains(field)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unsupported sort field: " + field);
    }
    Sort.Direction direction =
        parts.length > 1 && "desc".equalsIgnoreCase(parts[1].strip())
            ? Sort.Direction.DESC
            : Sort.Direction.ASC;
    return Sort.by(direction, field);
  }

  private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
    try {
      return Enum.valueOf(type, value.strip().toUpperCase(java.util.Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, "Unsupported value: " + value);
    }
  }
}
