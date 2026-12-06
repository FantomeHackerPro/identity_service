package fr.ece.identity_service.session.services;

import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.session.dtos.response.SessionEventResponse;
import fr.ece.identity_service.session.dtos.response.SessionRevocationResponse;
import fr.ece.identity_service.session.dtos.response.UserSessionResponse;
import fr.ece.identity_service.session.entities.SessionEventType;
import java.time.Instant;
import java.util.UUID;

/** Contrat métier principal du module {@code session} (`SES-001`..`SES-020`). */
public interface SessionService {

  PageResponse<UserSessionResponse> listMySessions(
      String keycloakSubject, String currentSid, int page, int size);

  UserSessionResponse getMyCurrentSession(String keycloakSubject, String currentSid);

  SessionRevocationResponse revokeMySession(
      String keycloakSubject, UUID sessionId, String correlationId);

  SessionRevocationResponse revokeMyOtherSessions(
      String keycloakSubject, String currentSid, String correlationId);

  PageResponse<UserSessionResponse> listUserSessionsForAdmin(
      UUID userId, String actorSubject, String correlationId, int page, int size);

  SessionRevocationResponse revokeUserSessionForAdmin(
      UUID userId, UUID sessionId, String actorSubject, String correlationId);

  SessionRevocationResponse revokeAllUserSessionsForAdmin(
      UUID userId, String actorSubject, String correlationId);

  PageResponse<SessionEventResponse> getMyHistory(
      String keycloakSubject,
      Instant from,
      Instant to,
      SessionEventType eventType,
      int page,
      int size);

  PageResponse<SessionEventResponse> getUserHistoryForAdmin(
      UUID userId,
      Instant from,
      Instant to,
      SessionEventType eventType,
      String actorSubject,
      String correlationId,
      int page,
      int size);
}
