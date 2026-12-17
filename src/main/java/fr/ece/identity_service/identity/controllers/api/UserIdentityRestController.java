package fr.ece.identity_service.identity.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.identity.dtos.request.UserIdentityUpdateRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import fr.ece.identity_service.identity.services.UserIdentityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contrôleur REST fin du module {@code identity} sous {@code /api/v1}. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Identities", description = "Gestion de l'identité ASPEN et du profil utilisateur")
public class UserIdentityRestController {

  private final UserIdentityService userIdentityService;

  @GetMapping("/identities/me")
  @Operation(summary = "Consulter son propre profil ASPEN")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Profil ASPEN du titulaire actif"),
    @ApiResponse(
        responseCode = "401",
        description = "JWT absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Compte non actif ou accès refusé",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
    String subject = jwt != null ? jwt.getSubject() : null;
    return ResponseEntity.ok(userIdentityService.getByKeycloakSubject(subject));
  }

  @PatchMapping("/identities/me")
  @Operation(summary = "Modifier les champs personnels autorisés de son profil ASPEN")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Profil mis à jour"),
    @ApiResponse(
        responseCode = "400",
        description = "Données de requête invalides",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "JWT absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Compte non actif ou accès refusé",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> updateMe(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UserIdentityUpdateRequest request) {
    String subject = jwt != null ? jwt.getSubject() : null;
    return ResponseEntity.ok(userIdentityService.updateProfileByKeycloakSubject(subject, request));
  }

  @GetMapping("/identities/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_READ, #id.toString())")
  @Operation(summary = "Consulter une identité tierce selon permission")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Identité trouvée"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_READ refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserIdentityResponse> getById(@PathVariable UUID id) {
    return ResponseEntity.ok(userIdentityService.getById(id));
  }

  @GetMapping("/admin/identities")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).USER_LIST)")
  @Operation(summary = "Lister et filtrer les identités ASPEN (pagination bornée)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page d'identités ASPEN"),
    @ApiResponse(
        responseCode = "400",
        description = "Paramètre de tri ou filtre invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission USER_LIST refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible (fail-closed)",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<UserIdentityResponse>> listAdminIdentities(
      @RequestParam(required = false) AccountStatus status,
      @RequestParam(required = false) AccountType accountType,
      @RequestParam(required = false) String email,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "createdAt,desc") String sort) {
    return ResponseEntity.ok(
        userIdentityService.searchIdentities(status, accountType, email, page, size, sort));
  }
}
