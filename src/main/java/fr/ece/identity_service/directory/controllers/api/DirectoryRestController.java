package fr.ece.identity_service.directory.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.directory.dtos.request.DirectorySearchCriteria;
import fr.ece.identity_service.directory.dtos.response.DirectoryProfessionalProfileResponse;
import fr.ece.identity_service.directory.dtos.response.DirectoryUserProfileResponse;
import fr.ece.identity_service.directory.dtos.response.DirectoryUserSummaryResponse;
import fr.ece.identity_service.directory.services.DirectoryService;
import fr.ece.identity_service.enums.AvailabilityStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin du module {@code directory} sous {@code /api/v1/directory}
 * (`DIR-001`..`DIR-015`, PRD Nouvelles Fonctionnalités §6.3).
 */
@RestController
@RequestMapping("/api/v1/directory")
@RequiredArgsConstructor
@Tag(
    name = "Directory",
    description =
        "Annuaire, recherche multi-critères et consultation de profils selon visibilité et contexte")
public class DirectoryRestController {

  private final DirectoryService directoryService;

  @GetMapping("/users")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).DIRECTORY_SEARCH)")
  @Operation(
      summary =
          "Recherche multi-critères paginée dans l'annuaire ASPEN selon contexte et visibilité")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page de résultats annuaire filtrés"),
    @ApiResponse(
        responseCode = "400",
        description = "Critères de recherche, pagination ou tri invalides",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission ou appartenance contextuelle refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service ou PM Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<DirectoryUserSummaryResponse>> searchUsers(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String email,
      @RequestParam(required = false) List<String> skills,
      @RequestParam(required = false) List<String> languages,
      @RequestParam(required = false) String certification,
      @RequestParam(required = false) String education,
      @RequestParam(required = false) AvailabilityStatus availability,
      @RequestParam(required = false) UUID organizationId,
      @RequestParam(required = false) UUID projectId,
      @RequestParam(defaultValue = "false") boolean includeInactive,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(required = false) String sort,
      HttpServletRequest httpRequest) {
    DirectorySearchCriteria criteria =
        new DirectorySearchCriteria(
            q,
            email,
            skills,
            languages,
            certification,
            education,
            availability,
            organizationId,
            projectId,
            includeInactive,
            page,
            size,
            sort);
    return ResponseEntity.ok(
        directoryService.searchUsers(
            jwt.getSubject(), criteria, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/users/{userId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).DIRECTORY_READ, #userId.toString())")
  @Operation(summary = "Consulter la fiche annuaire d'un utilisateur selon la visibilité autorisée")
  public ResponseEntity<DirectoryUserProfileResponse> getUserProfile(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID userId,
      @RequestParam(required = false) UUID organizationId,
      @RequestParam(required = false) UUID projectId,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        directoryService.getUserProfile(
            jwt.getSubject(),
            userId,
            organizationId,
            projectId,
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/users/{userId}/professional-profile")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).DIRECTORY_READ, #userId.toString())")
  @Operation(summary = "Consulter les informations professionnelles visibles d'un utilisateur")
  public ResponseEntity<DirectoryProfessionalProfileResponse> getUserProfessionalProfile(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID userId,
      @RequestParam(required = false) UUID organizationId,
      @RequestParam(required = false) UUID projectId,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        directoryService.getUserProfessionalProfile(
            jwt.getSubject(),
            userId,
            organizationId,
            projectId,
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }
}
