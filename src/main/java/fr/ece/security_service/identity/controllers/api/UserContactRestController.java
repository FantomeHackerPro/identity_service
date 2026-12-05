package fr.ece.security_service.identity.controllers.api;

import fr.ece.security_service.configs.exception.ApiErrorResponse;
import fr.ece.security_service.identity.dtos.request.UserContactCreateRequest;
import fr.ece.security_service.identity.dtos.response.UserContactResponse;
import fr.ece.security_service.identity.services.UserContactService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Contrôleur REST fin des coordonnées complémentaires du profil authentifié (`/me/contacts`). */
@RestController
@RequestMapping("/api/v1/identities/me/contacts")
@RequiredArgsConstructor
@Tag(name = "Identities", description = "Gestion de l'identité ASPEN et du profil utilisateur")
public class UserContactRestController {

  private final UserContactService userContactService;

  @GetMapping
  @Operation(summary = "Lister ses coordonnées complémentaires")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Coordonnées de l'utilisateur authentifié"),
    @ApiResponse(
        responseCode = "403",
        description = "Compte non actif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<List<UserContactResponse>> listMyContacts(
      @AuthenticationPrincipal Jwt jwt) {
    String subject = jwt != null ? jwt.getSubject() : null;
    return ResponseEntity.ok(userContactService.listByKeycloakSubject(subject));
  }

  @PostMapping
  @Operation(summary = "Ajouter une coordonnée complémentaire")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Coordonnée créée"),
    @ApiResponse(
        responseCode = "400",
        description = "Données invalides",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Compte non actif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserContactResponse> addMyContact(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UserContactCreateRequest request) {
    String subject = jwt != null ? jwt.getSubject() : null;
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(userContactService.addByKeycloakSubject(subject, request));
  }

  @DeleteMapping("/{contactId}")
  @Operation(summary = "Supprimer une coordonnée complémentaire")
  @ApiResponses({
    @ApiResponse(responseCode = "204", description = "Coordonnée supprimée"),
    @ApiResponse(
        responseCode = "404",
        description = "Coordonnée introuvable pour l'utilisateur",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<Void> deleteMyContact(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID contactId) {
    String subject = jwt != null ? jwt.getSubject() : null;
    userContactService.deleteByKeycloakSubject(subject, contactId);
    return ResponseEntity.noContent().build();
  }
}
