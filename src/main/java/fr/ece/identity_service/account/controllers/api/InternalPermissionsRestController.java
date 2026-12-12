package fr.ece.identity_service.account.controllers.api;

import fr.ece.identity_service.account.dtos.request.PermissionsSyncRequest;
import fr.ece.identity_service.account.services.PermissionsSyncService;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.SecurityProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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
 */
@RestController
@RequestMapping("/api/v1/internal")
@RequiredArgsConstructor
@Tag(name = "Internal", description = "Endpoints internes service-à-service")
public class InternalPermissionsRestController {

  private final PermissionsSyncService permissionsSyncService;
  private final SecurityProperties securityProperties;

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
    String clientId = resolveClientId(jwt);
    List<String> allowed = securityProperties.internal().allowedClientIds();
    if (clientId == null || !allowed.contains(clientId)) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Service client not allowed");
    }
    permissionsSyncService.syncPermissions(request.subject(), request.permissions());
    return ResponseEntity.noContent().build();
  }

  private static String resolveClientId(Jwt jwt) {
    if (jwt == null) {
      return null;
    }
    String azp = jwt.getClaimAsString("azp");
    if (azp != null && !azp.isBlank()) {
      return azp.strip();
    }
    String clientId = jwt.getClaimAsString("client_id");
    return clientId != null && !clientId.isBlank() ? clientId.strip() : null;
  }
}
