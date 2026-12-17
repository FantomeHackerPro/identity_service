package fr.ece.identity_service.account.controllers.api;

import fr.ece.identity_service.account.dtos.response.InternalAccountStatusResponse;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.security.InternalServiceAuthGuard;
import fr.ece.identity_service.identity.services.UserIdentityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint interne service-à-service (token {@code client_credentials} Keycloak) de lecture du
 * statut applicatif d'un sujet, consommé par le Security Service pour les décisions sensibles
 * (vérification du statut de compte, fail-closed côté appelant).
 *
 * <p>Le moindre privilège est appliqué par une double barrière : liste blanche de clients de
 * service ({@code aspen.security.internal.allowed-client-ids}) puis scopes techniques requis
 * ({@code aspen.security.internal.required-scopes}).
 */
@RestController
@RequestMapping("/api/v1/internal")
@RequiredArgsConstructor
@Tag(name = "Internal", description = "Endpoints internes service-à-service")
public class InternalAccountStatusRestController {

  private final UserIdentityService userIdentityService;
  private final InternalServiceAuthGuard internalServiceAuthGuard;

  @GetMapping("/subjects/{subject}/status")
  @Operation(summary = "Consulter le statut applicatif d'un sujet Keycloak")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Statut du compte retourné"),
    @ApiResponse(responseCode = "403", description = "Client appelant non autorisé"),
    @ApiResponse(responseCode = "404", description = "Sujet sans identité ASPEN")
  })
  public ResponseEntity<InternalAccountStatusResponse> accountStatus(
      @AuthenticationPrincipal Jwt jwt, @PathVariable String subject) {
    internalServiceAuthGuard.requireAllowedServiceClient(jwt);
    var identity =
        userIdentityService
            .findAccountViewBySubjectOrId(subject)
            .orElseThrow(
                () ->
                    new ApiException(
                        ErrorCode.IDENTITY_NOT_FOUND, "No ASPEN identity for the given subject"));
    return ResponseEntity.ok(new InternalAccountStatusResponse(subject, identity.status()));
  }
}
