package fr.ece.identity_service.professional.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.professional.dtos.request.CertificationCreateRequest;
import fr.ece.identity_service.professional.dtos.request.CertificationUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.CertificationVerificationRequest;
import fr.ece.identity_service.professional.dtos.request.ProfessionalProfilePatchRequest;
import fr.ece.identity_service.professional.dtos.request.ProfessionalProfilePutRequest;
import fr.ece.identity_service.professional.dtos.request.UserAvailabilityPutRequest;
import fr.ece.identity_service.professional.dtos.request.UserEducationCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserEducationUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserLanguageAddRequest;
import fr.ece.identity_service.professional.dtos.request.UserLanguageUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalExperienceCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalExperienceUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalLinkCreateRequest;
import fr.ece.identity_service.professional.dtos.request.UserProfessionalLinkUpdateRequest;
import fr.ece.identity_service.professional.dtos.request.UserSkillAddRequest;
import fr.ece.identity_service.professional.dtos.request.UserSkillUpdateRequest;
import fr.ece.identity_service.professional.dtos.response.CertificationResponse;
import fr.ece.identity_service.professional.dtos.response.LanguageCatalogResponse;
import fr.ece.identity_service.professional.dtos.response.SkillCatalogResponse;
import fr.ece.identity_service.professional.dtos.response.UserAvailabilityResponse;
import fr.ece.identity_service.professional.dtos.response.UserEducationResponse;
import fr.ece.identity_service.professional.dtos.response.UserLanguageResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalExperienceResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalLinkResponse;
import fr.ece.identity_service.professional.dtos.response.UserProfessionalProfileResponse;
import fr.ece.identity_service.professional.dtos.response.UserSkillResponse;
import fr.ece.identity_service.professional.services.ProfessionalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrôleur REST fin du module {@code professional} sous {@code /api/v1/professional}
 * (`PRO-001`..`PRO-017`, PRD Nouvelles Fonctionnalités §8.2).
 */
@RestController
@RequestMapping("/api/v1/professional")
@RequiredArgsConstructor
@Tag(
    name = "Professional",
    description =
        "Profil professionnel, compétences, expériences, certifications, formations, langues, disponibilités et liens")
public class ProfessionalRestController {

  private final ProfessionalService professionalService;

  @GetMapping("/me")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Consulter son profil professionnel complet")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Profil professionnel"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserProfessionalProfileResponse> getMyProfile(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "false") boolean includeArchived) {
    return ResponseEntity.ok(professionalService.getMyProfile(jwt.getSubject(), includeArchived));
  }

  @PutMapping("/me")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Créer ou remplacer les informations générales du profil professionnel")
  public ResponseEntity<UserProfessionalProfileResponse> replaceMyProfile(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody ProfessionalProfilePutRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.replaceMyProfile(
            jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PatchMapping("/me")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Modifier partiellement les informations générales du profil professionnel")
  public ResponseEntity<UserProfessionalProfileResponse> patchMyProfile(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody ProfessionalProfilePatchRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.patchMyProfile(
            jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/catalog/skills")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister le catalogue des compétences")
  public ResponseEntity<List<SkillCatalogResponse>> listSkillCatalog() {
    return ResponseEntity.ok(professionalService.listSkillCatalog());
  }

  @GetMapping("/me/skills")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister ses compétences déclarées")
  public ResponseEntity<List<UserSkillResponse>> listMySkills(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "false") boolean includeArchived) {
    return ResponseEntity.ok(professionalService.listMySkills(jwt.getSubject(), includeArchived));
  }

  @PostMapping("/me/skills")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Ajouter une compétence catalogue ou personnalisée")
  public ResponseEntity<UserSkillResponse> addMySkill(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserSkillAddRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            professionalService.addMySkill(
                jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PatchMapping("/me/skills/{skillId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Modifier ou archiver une compétence")
  public ResponseEntity<UserSkillResponse> updateMySkill(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID skillId,
      @Valid @RequestBody UserSkillUpdateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.updateMySkill(
            jwt.getSubject(), skillId, request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/me/skills/{skillId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Supprimer logiquement une compétence")
  public ResponseEntity<Void> deleteMySkill(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID skillId,
      HttpServletRequest httpRequest) {
    professionalService.deleteMySkill(
        jwt.getSubject(), skillId, CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/me/experiences")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister ses expériences professionnelles")
  public ResponseEntity<List<UserProfessionalExperienceResponse>> listMyExperiences(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "false") boolean includeArchived) {
    return ResponseEntity.ok(
        professionalService.listMyExperiences(jwt.getSubject(), includeArchived));
  }

  @PostMapping("/me/experiences")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Ajouter une expérience professionnelle")
  public ResponseEntity<UserProfessionalExperienceResponse> addMyExperience(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserProfessionalExperienceCreateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            professionalService.addMyExperience(
                jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PatchMapping("/me/experiences/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Modifier ou archiver une expérience professionnelle")
  public ResponseEntity<UserProfessionalExperienceResponse> updateMyExperience(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @Valid @RequestBody UserProfessionalExperienceUpdateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.updateMyExperience(
            jwt.getSubject(), id, request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/me/experiences/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Supprimer logiquement une expérience professionnelle")
  public ResponseEntity<Void> deleteMyExperience(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest httpRequest) {
    professionalService.deleteMyExperience(
        jwt.getSubject(), id, CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/me/certifications")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister ses certifications")
  public ResponseEntity<List<CertificationResponse>> listMyCertifications(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "false") boolean includeArchived) {
    return ResponseEntity.ok(
        professionalService.listMyCertifications(jwt.getSubject(), includeArchived));
  }

  @PostMapping("/me/certifications")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Déclarer une certification")
  public ResponseEntity<CertificationResponse> addMyCertification(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody CertificationCreateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            professionalService.addMyCertification(
                jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PatchMapping("/me/certifications/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Modifier ou archiver une certification")
  public ResponseEntity<CertificationResponse> updateMyCertification(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @Valid @RequestBody CertificationUpdateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.updateMyCertification(
            jwt.getSubject(), id, request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/me/certifications/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Supprimer logiquement une certification")
  public ResponseEntity<Void> deleteMyCertification(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest httpRequest) {
    professionalService.deleteMyCertification(
        jwt.getSubject(), id, CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/users/{userId}/certifications/{certificationId}/verification")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).CERTIFICATION_VERIFY, #certificationId.toString())")
  @Operation(summary = "Vérification administrative d'une certification utilisateur")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Statut de vérification mis à jour"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission CERTIFICATION_VERIFY refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<CertificationResponse> verifyUserCertification(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID userId,
      @PathVariable UUID certificationId,
      @Valid @RequestBody CertificationVerificationRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.verifyUserCertification(
            userId,
            certificationId,
            request,
            jwt.getSubject(),
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/me/educations")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister ses diplômes et formations")
  public ResponseEntity<List<UserEducationResponse>> listMyEducations(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "false") boolean includeArchived) {
    return ResponseEntity.ok(
        professionalService.listMyEducations(jwt.getSubject(), includeArchived));
  }

  @PostMapping("/me/educations")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Ajouter un diplôme ou une formation")
  public ResponseEntity<UserEducationResponse> addMyEducation(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserEducationCreateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            professionalService.addMyEducation(
                jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PatchMapping("/me/educations/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Modifier ou archiver une formation")
  public ResponseEntity<UserEducationResponse> updateMyEducation(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @Valid @RequestBody UserEducationUpdateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.updateMyEducation(
            jwt.getSubject(), id, request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/me/educations/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Supprimer logiquement une formation")
  public ResponseEntity<Void> deleteMyEducation(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest httpRequest) {
    professionalService.deleteMyEducation(
        jwt.getSubject(), id, CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/catalog/languages")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister le catalogue des langues")
  public ResponseEntity<List<LanguageCatalogResponse>> listLanguageCatalog() {
    return ResponseEntity.ok(professionalService.listLanguageCatalog());
  }

  @GetMapping("/me/languages")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister ses langues maîtrisées")
  public ResponseEntity<List<UserLanguageResponse>> listMyLanguages(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "false") boolean includeArchived) {
    return ResponseEntity.ok(
        professionalService.listMyLanguages(jwt.getSubject(), includeArchived));
  }

  @PostMapping("/me/languages")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Ajouter une langue maîtrisée")
  public ResponseEntity<UserLanguageResponse> addMyLanguage(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserLanguageAddRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            professionalService.addMyLanguage(
                jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PatchMapping("/me/languages/{languageId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Modifier ou archiver une langue maîtrisée")
  public ResponseEntity<UserLanguageResponse> updateMyLanguage(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID languageId,
      @Valid @RequestBody UserLanguageUpdateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.updateMyLanguage(
            jwt.getSubject(),
            languageId,
            request,
            CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/me/languages/{languageId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Supprimer logiquement une langue")
  public ResponseEntity<Void> deleteMyLanguage(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID languageId,
      HttpServletRequest httpRequest) {
    professionalService.deleteMyLanguage(
        jwt.getSubject(), languageId, CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/me/availability")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Consulter sa disponibilité professionnelle courante")
  public ResponseEntity<UserAvailabilityResponse> getMyCurrentAvailability(
      @AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(professionalService.getMyCurrentAvailability(jwt.getSubject()));
  }

  @PutMapping("/me/availability")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Définir une nouvelle disponibilité professionnelle (archive l'historique)")
  public ResponseEntity<UserAvailabilityResponse> putMyAvailability(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserAvailabilityPutRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.putMyAvailability(
            jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/me/availability/history")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Consulter l'historique complet de ses disponibilités")
  public ResponseEntity<List<UserAvailabilityResponse>> listMyAvailabilityHistory(
      @AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(professionalService.listMyAvailabilityHistory(jwt.getSubject()));
  }

  @GetMapping("/me/links")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_READ_OWN)")
  @Operation(summary = "Lister ses liens professionnels externes")
  public ResponseEntity<List<UserProfessionalLinkResponse>> listMyLinks(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "false") boolean includeArchived) {
    return ResponseEntity.ok(professionalService.listMyLinks(jwt.getSubject(), includeArchived));
  }

  @PostMapping("/me/links")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Ajouter un lien professionnel externe (HTTP/HTTPS)")
  public ResponseEntity<UserProfessionalLinkResponse> addMyLink(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserProfessionalLinkCreateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            professionalService.addMyLink(
                jwt.getSubject(), request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @PatchMapping("/me/links/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Modifier ou archiver un lien professionnel")
  public ResponseEntity<UserProfessionalLinkResponse> updateMyLink(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @Valid @RequestBody UserProfessionalLinkUpdateRequest request,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        professionalService.updateMyLink(
            jwt.getSubject(), id, request, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/me/links/{id}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).PROFESSIONAL_WRITE_OWN)")
  @Operation(summary = "Supprimer logiquement un lien professionnel")
  public ResponseEntity<Void> deleteMyLink(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest httpRequest) {
    professionalService.deleteMyLink(
        jwt.getSubject(), id, CorrelationIdFilter.resolveTraceId(httpRequest));
    return ResponseEntity.noContent().build();
  }
}
