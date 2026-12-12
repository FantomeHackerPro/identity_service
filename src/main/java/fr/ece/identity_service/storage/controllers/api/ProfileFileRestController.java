package fr.ece.identity_service.storage.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.storage.dtos.request.ProfileFileCompleteRequest;
import fr.ece.identity_service.storage.dtos.request.ProfileFileUploadInitRequest;
import fr.ece.identity_service.storage.dtos.response.ProfileFileDownloadResponse;
import fr.ece.identity_service.storage.dtos.response.ProfileFileResponse;
import fr.ece.identity_service.storage.dtos.response.ProfileFileUploadInitResponse;
import fr.ece.identity_service.storage.services.ProfileFileService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin du module {@code storage} sous {@code /api/v1/profile-files}
 * (`STO-001`..`STO-015`, PRD Nouvelles Fonctionnalités §7.2).
 */
@RestController
@RequestMapping("/api/v1/profile-files")
@RequiredArgsConstructor
@Tag(
    name = "Storage",
    description = "Gestion des métadonnées de fichiers et URLs pré-signées Object Storage")
public class ProfileFileRestController {

  private final ProfileFileService profileFileService;

  @PostMapping("/uploads")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_WRITE_OWN)")
  @Operation(summary = "Initialiser un dépôt de fichier avec URL pré-signée temporaire")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Upload initialisé et URL pré-signée émise"),
    @ApiResponse(
        responseCode = "400",
        description = "Catégorie, MIME, extension ou taille invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission STORAGE_WRITE_OWN refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Conflit d'idempotence",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service ou Object Storage indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ProfileFileUploadInitResponse> initiateUpload(
      @AuthenticationPrincipal Jwt jwt,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
      @Valid @RequestBody ProfileFileUploadInitRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            profileFileService.initiateUpload(
                jwt.getSubject(),
                request,
                idempotencyKey,
                CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PostMapping("/{fileId}/complete")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_WRITE_OWN, #fileId.toString())")
  @Operation(summary = "Finaliser et vérifier un dépôt auprès d'Object Storage")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Fichier vérifié et marqué AVAILABLE"),
    @ApiResponse(
        responseCode = "400",
        description = "Type réel, taille ou empreinte non conforme",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Fichier introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service ou Object Storage indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<ProfileFileResponse> completeUpload(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID fileId,
      @Valid @RequestBody(required = false) ProfileFileCompleteRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        profileFileService.completeUpload(
            jwt.getSubject(), fileId, request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/me")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_READ_OWN)")
  @Operation(summary = "Lister ses fichiers de profil (pagination bornée)")
  public ResponseEntity<PageResponse<ProfileFileResponse>> listMyFiles(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) ProfileFileCategory category,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok(
        profileFileService.listMyFiles(jwt.getSubject(), category, page, size));
  }

  @GetMapping("/{fileId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_READ_OWN, #fileId.toString())")
  @Operation(summary = "Consulter les métadonnées autorisées d'un de ses fichiers")
  public ResponseEntity<ProfileFileResponse> getMyFile(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID fileId) {
    return ResponseEntity.ok(profileFileService.getMyFile(jwt.getSubject(), fileId));
  }

  @GetMapping("/{fileId}/download")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_READ_OWN, #fileId.toString())")
  @Operation(summary = "Obtenir une URL pré-signée temporaire de téléchargement")
  public ResponseEntity<ProfileFileDownloadResponse> downloadMyFile(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID fileId, HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        profileFileService.generateMyDownloadUrl(
            jwt.getSubject(), fileId, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/{fileId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_DELETE_OWN, #fileId.toString())")
  @Operation(summary = "Supprimer un fichier côté Object Storage et marquer DELETED")
  public ResponseEntity<Void> deleteMyFile(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID fileId, HttpServletRequest httpRequest) {
    profileFileService.deleteMyFile(
        jwt.getSubject(), fileId, CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{fileId}/certifications/{certificationId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_WRITE_OWN, #fileId.toString())")
  @Operation(summary = "Associer un justificatif AVAILABLE à une certification professionnelle")
  public ResponseEntity<CertificationResponse> attachToCertification(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID fileId,
      @PathVariable UUID certificationId,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        profileFileService.attachMyFileToCertification(
            jwt.getSubject(),
            fileId,
            certificationId,
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/users/{userId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_READ_USER, #userId.toString())")
  @Operation(summary = "Consultation administrative paginée des fichiers d'un utilisateur")
  public ResponseEntity<PageResponse<ProfileFileResponse>> listUserFilesForAdmin(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID userId,
      @RequestParam(required = false) ProfileFileCategory category,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        profileFileService.listUserFilesForAdmin(
            userId,
            category,
            page,
            size,
            jwt.getSubject(),
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/users/{userId}/{fileId}/download")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_READ_USER, #fileId.toString())")
  @Operation(summary = "Téléchargement administratif temporaire d'un fichier utilisateur")
  public ResponseEntity<ProfileFileDownloadResponse> downloadUserFileForAdmin(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID userId,
      @PathVariable UUID fileId,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        profileFileService.generateUserDownloadUrlForAdmin(
            userId, fileId, jwt.getSubject(), CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/users/{userId}/{fileId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).STORAGE_DELETE_USER, #fileId.toString())")
  @Operation(summary = "Suppression administrative d'un fichier utilisateur")
  public ResponseEntity<Void> deleteUserFileForAdmin(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID userId,
      @PathVariable UUID fileId,
      HttpServletRequest httpRequest) {
    profileFileService.deleteUserFileForAdmin(
        userId, fileId, jwt.getSubject(), CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }
}
