package fr.ece.identity_service.account.controllers.api;

import fr.ece.identity_service.account.services.AccountOperationService;
import fr.ece.identity_service.account.services.ActivationService;
import fr.ece.identity_service.account.services.EmailChangeService;
import fr.ece.identity_service.account.services.EmailVerificationConfirmationService;
import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.identity_service.identity.dtos.request.UserIdentityEmailChangeRequest;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin du module {@code account} orchestrant la création contrôlée avec liaison
 * Keycloak, la confirmation d'activation et le changement d'email via Keycloak.
 */
@RestController
@RequestMapping("/api/v1/identities")
@RequiredArgsConstructor
@Tag(name = "Identities", description = "Gestion de l'identité ASPEN et du profil utilisateur")
public class AccountOperationRestController {

  private final AccountOperationService accountOperationService;
  private final EmailVerificationConfirmationService emailVerificationConfirmationService;
  private final EmailChangeService emailChangeService;
  private final ActivationService activationService;

  @PostMapping
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_CREATE)")
  @Operation(summary = "Créer une identité ASPEN et initier le compte Keycloak")
  @ApiResponses({
    @ApiResponse(
        responseCode = "201",
        description =
            "Identité créée en PENDING_VERIFICATION (ou lien d'activation renvoyé à une identité PENDING_VERIFICATION existante, sans doublon)"),
    @ApiResponse(
        responseCode = "400",
        description = "Requête invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_CREATE refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Email déjà existant ou conflit d'idempotence",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> create(
      @Valid @RequestBody UserIdentityCreateRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    String actorSubject = jwt != null ? jwt.getSubject() : null;
    String traceId = CorrelationIdFilter.resolveTraceId(httpRequest);
    UserIdentityResponse response =
        accountOperationService.createIdentityAndLinkKeycloak(
            request, idempotencyKey, actorSubject, traceId);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @PostMapping("/{id}/email-verification/confirmation")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_ENABLE, #id.toString())")
  @Operation(summary = "Confirmer la vérification email Keycloak et activer l'identité ASPEN")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Identité activée (ACTIVE)"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_ENABLE refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Email non encore vérifié dans Keycloak ou transition invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Dépendance externe indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> confirmEmailVerification(
      @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, HttpServletRequest httpRequest) {
    String actorSubject = jwt != null ? jwt.getSubject() : null;
    String traceId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(
        emailVerificationConfirmationService.confirmEmailVerification(id, actorSubject, traceId));
  }

  @PostMapping("/{id}/activation/resend")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_ENABLE, #id.toString())")
  @Operation(summary = "Renvoyer le lien d'activation combiné (vérification email + mot de passe)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Lien d'activation renvoyé"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_ENABLE refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Identité non éligible au renvoi d'activation",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "429",
        description = "Renvoi trop rapproché (protections anti-abus)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> resendActivation(
      @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, HttpServletRequest httpRequest) {
    String actorSubject = jwt != null ? jwt.getSubject() : null;
    String traceId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(activationService.resendActivation(id, actorSubject, traceId));
  }

  @PatchMapping("/me/email")
  @Operation(summary = "Initier un changement d'email via Keycloak (workflow distinct)")
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Demande de changement initiée (pendingEmail)"),
    @ApiResponse(
        responseCode = "409",
        description = "Conflit email ou état invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> initiateMyEmailChange(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserIdentityEmailChangeRequest request,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      HttpServletRequest httpRequest) {
    String subject = jwt != null ? jwt.getSubject() : null;
    String traceId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(
        emailChangeService.initiateEmailChange(subject, request, idempotencyKey, traceId));
  }

  @PostMapping("/me/email/confirmation")
  @Operation(
      summary = "Confirmer et appliquer le changement d'email une fois vérifié dans Keycloak")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Nouvel email appliqué"),
    @ApiResponse(
        responseCode = "409",
        description = "Aucun changement en attente ou email non vérifié",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> confirmMyEmailChange(
      @AuthenticationPrincipal Jwt jwt,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      HttpServletRequest httpRequest) {
    String subject = jwt != null ? jwt.getSubject() : null;
    String traceId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(
        emailChangeService.confirmEmailChange(subject, idempotencyKey, traceId));
  }
}
