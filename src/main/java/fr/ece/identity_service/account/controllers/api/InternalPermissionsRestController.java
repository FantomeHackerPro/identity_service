package fr.ece.identity_service.account.controllers.api;

import fr.ece.identity_service.account.dtos.request.PermissionsSyncRequest;
import fr.ece.identity_service.account.services.PermissionsSyncService;
import fr.ece.identity_service.configs.security.InternalServiceAuthGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint interne service-à-service (token {@code client_credentials} Keycloak) de republication
 * des codes de permission vers l'attribut utilisateur {@code permissions}.
 *
 * <p>Le moindre privilège est appliqué par une double barrière : liste blanche de clients de
 * service ({@code aspen.security.internal.allowed-client-ids}) puis scopes techniques requis
 * ({@code aspen.security.internal.required-scopes}, {@code ASP-ID-INC-06-004}).
 */
@RestController
@RequestMapping("/api/v1/internal")
@RequiredArgsConstructor
@Tag(name = "Internal", description = "Endpoints internes service-à-service")
public class InternalPermissionsRestController {

  private final PermissionsSyncService permissionsSyncService;
  private final InternalServiceAuthGuard internalServiceAuthGuard;

  @PostMapping("/permissions")
  @Operation(summary = "Republier les codes de permission d'un sujet vers Keycloak")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Attribut permissions mis à jour"),
    @ApiResponse(responseCode = "400", description = "Requête invalide"),
    @ApiResponse(responseCode = "403", description = "Client appelant non autorisé"),
    @ApiResponse(responseCode = "404", description = "Sujet sans identité ASPEN")
  })
  public ResponseEntity<Void> syncPermissions(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PermissionsSyncRequest request) {
    internalServiceAuthGuard.requireAllowedServiceClient(jwt);
    permissionsSyncService.syncPermissions(request.subject(), request.permissions());
    return ResponseEntity.noContent().build();
  }
}
