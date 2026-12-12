package fr.ece.identity_service.preferences.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPatchRequest;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPutRequest;
import fr.ece.identity_service.preferences.dtos.request.UserPreferencesUpdateRequest;
import fr.ece.identity_service.preferences.dtos.response.UserFieldVisibilityResponse;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesAdminViewResponse;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesResponse;
import fr.ece.identity_service.preferences.dtos.response.VisibilityMapResponse;
import fr.ece.identity_service.preferences.services.PreferencesService;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin du module {@code preferences} sous {@code /api/v1/preferences}
 * (`PRE-001`..`PRE-014`, PRD Nouvelles Fonctionnalités §9.2).
 */
@RestController
@RequestMapping("/api/v1/preferences")
@RequiredArgsConstructor
@Tag(
    name = "Preferences",
    description = "Préférences utilisateur (langue, notifications) et visibilité des champs")
public class PreferencesRestController {

  private final PreferencesService preferencesService;

  @GetMapping("/me")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PREFERENCES_READ_OWN)")
  @Operation(summary = "Consulter ses préférences générales résolues")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Préférences utilisateur"),
    @ApiResponse(
        responseCode = "401",
        description = "JWT absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission PREFERENCES_READ_OWN refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserPreferencesResponse> getMyPreferences(
      @AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(preferencesService.getMyPreferences(jwt.getSubject()));
  }

  @PatchMapping("/me")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PREFERENCES_WRITE_OWN)")
  @Operation(summary = "Modifier partiellement ses préférences générales (langue, notifications)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Préférences mises à jour"),
    @ApiResponse(
        responseCode = "400",
        description = "Option invalide ou tentative de désactivation de sécurité obligatoire",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission PREFERENCES_WRITE_OWN refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service ou Notification Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserPreferencesResponse> updateMyPreferences(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserPreferencesUpdateRequest request,
      HttpServletRequest httpRequest) {
    String correlationId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(
        preferencesService.updateMyPreferences(jwt.getSubject(), request, correlationId));
  }

  @GetMapping("/me/visibility")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PREFERENCES_READ_OWN)")
  @Operation(summary = "Consulter ses règles de visibilité (avec défaut restrictif PRIVATE)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Règles de visibilité résolues"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission PREFERENCES_READ_OWN refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<VisibilityMapResponse> getMyVisibility(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(preferencesService.getMyVisibility(jwt.getSubject()));
  }

  @PutMapping("/me/visibility")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PREFERENCES_WRITE_OWN)")
  @Operation(summary = "Remplacer ses règles de visibilité par champ")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Règles de visibilité remplacées"),
    @ApiResponse(
        responseCode = "400",
        description = "Clé de champ, niveau ou doublon invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission PREFERENCES_WRITE_OWN refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<VisibilityMapResponse> replaceMyVisibility(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserFieldVisibilityPutRequest request,
      HttpServletRequest httpRequest) {
    String correlationId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(
        preferencesService.replaceMyVisibility(jwt.getSubject(), request, correlationId));
  }

  @PatchMapping("/me/visibility/{fieldKey}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PREFERENCES_WRITE_OWN)")
  @Operation(summary = "Modifier la visibilité d'un champ ou d'une section")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Règle de visibilité mise à jour"),
    @ApiResponse(
        responseCode = "400",
        description = "Clé de champ ou niveau de visibilité invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission PREFERENCES_WRITE_OWN refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserFieldVisibilityResponse> patchMyFieldVisibility(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String fieldKey,
      @Valid @RequestBody UserFieldVisibilityPatchRequest request,
      HttpServletRequest httpRequest) {
    String correlationId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(
        preferencesService.patchMyFieldVisibility(
            jwt.getSubject(), fieldKey, request, correlationId));
  }

  @GetMapping("/users/{userId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PREFERENCES_READ_USER, #userId.toString())")
  @Operation(summary = "Consultation administrative des préférences et de la visibilité d'un tiers")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Préférences et visibilité du compte cible"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission PREFERENCES_READ_USER refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserPreferencesAdminViewResponse> getUserPreferencesForAdmin(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, HttpServletRequest httpRequest) {
    String correlationId = CorrelationIdFilter.resolveTraceId(httpRequest);
    return ResponseEntity.ok(
        preferencesService.getUserPreferencesForAdmin(userId, jwt.getSubject(), correlationId));
  }
}
