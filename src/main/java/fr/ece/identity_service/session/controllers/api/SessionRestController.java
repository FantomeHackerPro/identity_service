package fr.ece.identity_service.session.controllers.api;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.configs.web.CorrelationIdFilter;
import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.session.dtos.response.SessionEventResponse;
import fr.ece.identity_service.session.dtos.response.SessionLivenessResponse;
import fr.ece.identity_service.session.dtos.response.SessionRevocationResponse;
import fr.ece.identity_service.session.dtos.response.UserSessionResponse;
import fr.ece.identity_service.session.entities.SessionEventType;
import fr.ece.identity_service.session.services.SessionLivenessService;
import fr.ece.identity_service.session.services.SessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contrôleur REST fin du module {@code session} sous {@code /api/v1/sessions}. */
@RestController
@RequestMapping("/api/v1/sessions")
@RequiredArgsConstructor
@Tag(
    name = "Sessions",
    description = "Consultation des sessions Keycloak, révocation et historique de connexion")
public class SessionRestController {

  private final SessionService sessionService;
  private final SessionLivenessService sessionLivenessService;

  @GetMapping("/me/liveness")
  @Operation(summary = "Sonder la vivacité de sa session courante (sonde inter-services)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "État de vivacité de la session courante"),
    @ApiResponse(
        responseCode = "401",
        description = "JWT absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<SessionLivenessResponse> getMySessionLiveness(
      @AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(
        new SessionLivenessResponse(sessionLivenessService.isSessionActive(jwt)));
  }

  @GetMapping("/me")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_READ_OWN)")
  @Operation(summary = "Lister ses sessions actives auprès de Keycloak")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page de sessions actives"),
    @ApiResponse(
        responseCode = "401",
        description = "JWT absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_READ_OWN refusée ou compte inactif",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<UserSessionResponse>> listMySessions(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok(sessionService.listMySessions(subjectOf(jwt), sidOf(jwt), page, size));
  }

  @GetMapping("/me/current")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_READ_OWN)")
  @Operation(summary = "Consulter sa session courante identifiée par le claim sid")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Session courante active"),
    @ApiResponse(
        responseCode = "404",
        description = "Session courante introuvable ou sid absent",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<UserSessionResponse> getMyCurrentSession(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(sessionService.getMyCurrentSession(subjectOf(jwt), sidOf(jwt)));
  }

  @GetMapping("/me/history")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_HISTORY_READ_OWN)")
  @Operation(summary = "Consulter son historique de connexion paginé et filtrable")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page d'événements de session"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_HISTORY_READ_OWN refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<SessionEventResponse>> getMyHistory(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @RequestParam(required = false) SessionEventType eventType,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok(
        sessionService.getMyHistory(subjectOf(jwt), from, to, eventType, page, size));
  }

  @DeleteMapping("/me/{sessionId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_REVOKE_OWN, #sessionId.toString())")
  @Operation(summary = "Révoquer une de ses propres sessions auprès de Keycloak")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Session révoquée et confirmée par Keycloak"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_REVOKE_OWN refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Session introuvable pour cet utilisateur",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Session déjà terminée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<SessionRevocationResponse> revokeMySession(
      @PathVariable UUID sessionId,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        sessionService.revokeMySession(
            subjectOf(jwt), sessionId, CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/me/others")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_REVOKE_OWN)")
  @Operation(summary = "Révoquer toutes ses autres sessions en préservant la session courante")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Autres sessions révoquées"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_REVOKE_OWN refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "409",
        description = "Claim sid absent du jeton pour préserver la session courante",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<SessionRevocationResponse> revokeMyOtherSessions(
      @AuthenticationPrincipal Jwt jwt, HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        sessionService.revokeMyOtherSessions(
            subjectOf(jwt), sidOf(jwt), CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @GetMapping("/users/{userId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_READ_USER, #userId.toString())")
  @Operation(summary = "Lister les sessions actives d'un utilisateur tiers (admin scoped)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page de sessions actives"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_READ_USER refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<PageResponse<UserSessionResponse>> listUserSessionsForAdmin(
      @PathVariable UUID userId,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok(
        sessionService.listUserSessionsForAdmin(
            userId, subjectOf(jwt), CorrelationIdFilter.resolveTraceId(httpRequest), page, size));
  }

  @GetMapping("/users/{userId}/history")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_HISTORY_READ_USER, #userId.toString())")
  @Operation(summary = "Consulter l'historique de session d'un utilisateur tiers (admin scoped)")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Page d'événements de session"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_HISTORY_READ_USER refusée",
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
  public ResponseEntity<PageResponse<SessionEventResponse>> getUserHistoryForAdmin(
      @PathVariable UUID userId,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @RequestParam(required = false) SessionEventType eventType,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok(
        sessionService.getUserHistoryForAdmin(
            userId,
            from,
            to,
            eventType,
            subjectOf(jwt),
            CorrelationIdFilter.resolveTraceId(httpRequest),
            page,
            size));
  }

  @DeleteMapping("/users/{userId}/{sessionId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_REVOKE_USER, #userId.toString())")
  @Operation(summary = "Révocation administrative ciblée d'une session d'un utilisateur")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Session révoquée"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_REVOKE_USER refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité ou session introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<SessionRevocationResponse> revokeUserSessionForAdmin(
      @PathVariable UUID userId,
      @PathVariable UUID sessionId,
      @AuthenticationPrincipal Jwt jwt,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        sessionService.revokeUserSessionForAdmin(
            userId, sessionId, subjectOf(jwt), CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  @DeleteMapping("/users/{userId}")
  @PreAuthorize(
      "@securityDecisionService.hasPermission(authentication, T(fr.ece.identity_service.integration.security.PermissionCode).SESSION_REVOKE_ALL_USER, #userId.toString())")
  @Operation(summary = "Révocation administrative globale de toutes les sessions d'un utilisateur")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Sessions révoquées"),
    @ApiResponse(
        responseCode = "403",
        description = "Permission SESSION_REVOKE_ALL_USER refusée",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "404",
        description = "Identité introuvable",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "503",
        description = "Keycloak ou Security Service indisponible",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  public ResponseEntity<SessionRevocationResponse> revokeAllUserSessionsForAdmin(
      @PathVariable UUID userId, @AuthenticationPrincipal Jwt jwt, HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        sessionService.revokeAllUserSessionsForAdmin(
            userId, subjectOf(jwt), CorrelationIdFilter.resolveTraceId(httpRequest)));
  }

  private static String subjectOf(Jwt jwt) {
    return jwt != null ? jwt.getSubject() : null;
  }

  private static String sidOf(Jwt jwt) {
    return jwt != null ? jwt.getClaimAsString("sid") : null;
  }
}
