package fr.ece.identity_service.identity.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.identity.dtos.request.ReconciliationResolveRequest;
import fr.ece.identity_service.identity.dtos.request.ReconciliationTriggerRequest;
import fr.ece.identity_service.identity.dtos.response.ReconciliationDivergenceResponse;
import fr.ece.identity_service.identity.dtos.response.ReconciliationRunResponse;
import fr.ece.identity_service.identity.services.ReconciliationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin d'administration du moteur de réconciliation Identity ↔ Keycloak ({@code
 * /api/v1/admin/reconciliation} — {@code ASP-ID-INC-11-001..014}, {@code LOT-ID-11}).
 */
@RestController
@RequestMapping("/api/v1/admin/reconciliation")
@RequiredArgsConstructor
@Tag(
    name = "Admin Reconciliation",
    description = "Exécutions et résolution des divergences Identity ↔ Keycloak")
public class AdminReconciliationRestController {

  private final ReconciliationService reconciliationService;

  @PostMapping("/runs")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).RECONCILIATION_RUN)")
  @Operation(summary = "Déclencher une exécution de réconciliation (INCREMENTAL/FULL/TARGETED)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Exécution terminée (statut dans le run)"),
    @ApiResponse(
        responseCode = "400",
        description = "Requête invalide (type ou identité ciblée)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission RECONCILIATION_RUN refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ReconciliationRunResponse> triggerRun(
      @Valid @RequestBody ReconciliationTriggerRequest request,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        reconciliationService.triggerRun(request, actorSubject(jwt, httpRequest)));
  }

  @GetMapping("/runs")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).RECONCILIATION_READ)")
  @Operation(summary = "Lister les exécutions de réconciliation (pagination bornée)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page d'exécutions"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission RECONCILIATION_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<ReconciliationRunResponse>> listRuns(
      @RequestParam(required = false) String type,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "startedAt,desc") String sort) {
    return ResponseEntity.ok(reconciliationService.searchRuns(type, status, page, size, sort));
  }

  @GetMapping("/runs/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).RECONCILIATION_READ)")
  @Operation(summary = "Consulter le détail d'une exécution de réconciliation")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Exécution trouvée"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission RECONCILIATION_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Exécution introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ReconciliationRunResponse> getRun(@PathVariable UUID id) {
    return ResponseEntity.ok(reconciliationService.getRun(id));
  }

  @GetMapping("/divergences")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).RECONCILIATION_READ)")
  @Operation(summary = "Lister les divergences (filtres runId/statut, pagination bornée)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page de divergences"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission RECONCILIATION_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<ReconciliationDivergenceResponse>> listDivergences(
      @RequestParam(required = false) UUID runId,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "createdAt,desc") String sort) {
    return ResponseEntity.ok(
        reconciliationService.searchDivergences(runId, status, page, size, sort));
  }

  @GetMapping("/divergences/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).RECONCILIATION_READ)")
  @Operation(summary = "Consulter le détail d'une divergence")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Divergence trouvée"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission RECONCILIATION_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Divergence introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ReconciliationDivergenceResponse> getDivergence(@PathVariable UUID id) {
    return ResponseEntity.ok(reconciliationService.getDivergence(id));
  }

  @PostMapping("/divergences/{id}/resolve")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).RECONCILIATION_RESOLVE, #id.toString())")
  @Operation(summary = "Trancher une divergence (APPLY_LOCAL / APPLY_REMOTE / IGNORE)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Divergence tranchée"),
    @ApiResponse(
        responseCode = "400",
        description = "Décision non applicable à l'attribut",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission RECONCILIATION_RESOLVE refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Divergence introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Divergence déjà tranchée ou non résolvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ReconciliationDivergenceResponse> resolveDivergence(
      @PathVariable UUID id,
      @Valid @RequestBody ReconciliationResolveRequest request,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        reconciliationService.resolveDivergence(id, request, actorSubject(jwt, httpRequest)));
  }

  private static String actorSubject(Jwt jwt, HttpServletRequest request) {
    if (jwt != null && jwt.getSubject() != null) {
      return jwt.getSubject();
    }
    String traceId = CorrelationIdFilter.resolveTraceId(request);
    return traceId != null ? "trace:" + traceId : "system";
  }
}
