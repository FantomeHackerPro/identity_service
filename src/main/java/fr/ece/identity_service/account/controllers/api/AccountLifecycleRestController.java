package fr.ece.identity_service.account.controllers.api;

import fr.ece.identity_service.account.dtos.request.AccountLifecycleActionRequest;
import fr.ece.identity_service.account.services.AccountLifecycleService;
import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin d'administration du cycle de vie des comptes (`IDM-FR-020..024`,
 * `DEC-CONF-07`).
 */
@RestController
@RequestMapping("/api/v1/admin/identities")
@RequiredArgsConstructor
@Tag(
    name = "Admin Account Lifecycle",
    description = "Actions administratives sur le cycle de vie des identités ASPEN")
public class AccountLifecycleRestController {

  private final AccountLifecycleService accountLifecycleService;

  @PostMapping("/{id}/suspension")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_SUSPEND, #id.toString())")
  @Operation(summary = "Suspendre un compte utilisateur avec motif et révocation de sessions")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Compte suspendu (SUSPENDED)"),
    @ApiResponse(
        responseCode = "400",
        description = "Motif absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_SUSPEND refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Transition d'état interdite",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Dépendance externe indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> suspend(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) AccountLifecycleActionRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(
        accountLifecycleService.suspend(
            id,
            reason,
            idempotencyKey,
            subjectOf(jwt),
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PostMapping("/{id}/reactivation")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_ENABLE, #id.toString())")
  @Operation(
      summary = "Réactiver un compte suspendu, désactivé ou supprimé (dans la période de grâce)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Compte réactivé (ACTIVE)"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_ENABLE refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Transition interdite ou période de grâce expirée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Dépendance externe indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> reactivate(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) AccountLifecycleActionRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(
        accountLifecycleService.reactivate(
            id,
            reason,
            idempotencyKey,
            subjectOf(jwt),
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PostMapping("/{id}/disable")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_DISABLE, #id.toString())")
  @Operation(summary = "Désactiver administrativement un compte utilisateur")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Compte désactivé (DISABLED)"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_DISABLE refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Transition d'état interdite",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Dépendance externe indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> disable(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) AccountLifecycleActionRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(
        accountLifecycleService.disable(
            id,
            reason,
            idempotencyKey,
            subjectOf(jwt),
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_DELETE, #id.toString())")
  @Operation(summary = "Suppression logique (SAFE DELETE) d'un compte sans effacement en base")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Compte marqué DELETED avec deletedAt"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_DELETE refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Transition d'état interdite",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Dépendance externe indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> softDelete(
      @PathVariable UUID id,
      @Valid @RequestBody(required = false) AccountLifecycleActionRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    String reason = request != null ? request.reason() : null;
    return ResponseEntity.ok(
        accountLifecycleService.softDelete(
            id,
            reason,
            idempotencyKey,
            subjectOf(jwt),
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  private static String subjectOf(Jwt jwt) {
    return jwt != null ? jwt.getSubject() : null;
  }
}
