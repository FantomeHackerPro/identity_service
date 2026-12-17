package fr.ece.identity_service.identity.services;

import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.identity.dtos.request.ReconciliationResolveRequest;
import fr.ece.identity_service.identity.dtos.request.ReconciliationTriggerRequest;
import fr.ece.identity_service.identity.dtos.response.ReconciliationDivergenceResponse;
import fr.ece.identity_service.identity.dtos.response.ReconciliationRunResponse;
import java.util.UUID;

/**
 * Contrat du moteur de réconciliation Identity ↔ Keycloak ({@code ASP-ID-INC-11-001..014}, {@code
 * LOT-ID-11}) : exécutions incrémentale/complète/ciblée, détection et classification des
 * divergences par source d'autorité, politiques de résolution, corrections autorisées et interfaces
 * administratives de résolution.
 */
public interface ReconciliationService {

  /** Déclenche une exécution (manuelle ou planifiée) et retourne le run persisté. */
  ReconciliationRunResponse triggerRun(ReconciliationTriggerRequest request, String actor);

  /** Exécution incrémentale planifiée : identités modifiées depuis la dernière exécution. */
  ReconciliationRunResponse runIncremental(String actor);

  /** Exécution complète planifiée : toutes les identités non supprimées. */
  ReconciliationRunResponse runFull(String actor);

  /**
   * Purge les exécutions plus anciennes que {@code aspen.reconciliation.retention} (et leurs
   * divergences) — lot borné, planifiée quotidiennement.
   */
  int purgeExpiredRuns();

  PageResponse<ReconciliationRunResponse> searchRuns(
      String type, String status, int page, int size, String sort);

  ReconciliationRunResponse getRun(UUID runId);

  PageResponse<ReconciliationDivergenceResponse> searchDivergences(
      UUID runId, String status, int page, int size, String sort);

  ReconciliationDivergenceResponse getDivergence(UUID divergenceId);

  /**
   * Applique une décision humaine sur une divergence ({@code 11-008/013}) : {@code APPLY_LOCAL}
   * pousse la valeur Identity vers Keycloak, {@code APPLY_REMOTE} rapatrie la valeur Keycloak
   * (attributs non sensibles uniquement), {@code IGNORE} classe la divergence sans correction.
   */
  ReconciliationDivergenceResponse resolveDivergence(
      UUID divergenceId, ReconciliationResolveRequest request, String actor);
}
