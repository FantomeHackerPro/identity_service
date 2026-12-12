package fr.ece.identity_service.account.controllers.api;

import fr.ece.identity_service.account.dtos.response.AccountOperationResponse;
import fr.ece.identity_service.account.services.AccountOperationService;
import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.OperationStatus;
import fr.ece.identity_service.enums.OperationType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin d'administration et de reprise des opérations interservices ({@code
 * /api/v1/admin/account-operations}, MVP-09).
 */
@RestController
@RequestMapping("/api/v1/admin/account-operations")
@RequiredArgsConstructor
@Tag(
    name = "Admin Account Operations",
    description = "Consultation et reprise contrôlée des opérations interservices")
public class AdminAccountOperationRestController {

  private final AccountOperationService accountOperationService;

  @GetMapping
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).ACCOUNT_OPERATION_READ)")
  @Operation(summary = "Lister et filtrer les opérations interservices (pagination bornée)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page d'opérations interservices"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission ACCOUNT_OPERATION_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<AccountOperationResponse>> listOperations(
      @RequestParam(required = false) OperationStatus status,
      @RequestParam(required = false) OperationType operationType,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "createdAt,desc") String sort) {
    return ResponseEntity.ok(
        accountOperationService.searchOperations(
            status, operationType, from, to, page, size, sort));
  }

  @PostMapping("/{id}/retry")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).ACCOUNT_OPERATION_RETRY, #id.toString())")
  @Operation(summary = "Relancer une opération récupérable en échec transitoire")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Opération rejouée avec succès"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission ACCOUNT_OPERATION_RETRY refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Opération introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Opération non rejouable, déjà en cours ou verrouillée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Dépendance externe indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<AccountOperationResponse> retryOperation(
      @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, HttpServletRequest httpRequest) {
    String actorSubject = jwt != null ? jwt.getSubject() : null;
    String traceId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(accountOperationService.retryOperation(id, actorSubject, traceId));
  }
}
