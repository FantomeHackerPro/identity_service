package fr.ece.identity_service.account.services;

import fr.ece.identity_service.identity.dtos.request.UserIdentityEmailChangeRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;

/** Contrat d'orchestration du changement d'email via Keycloak. */
public interface EmailChangeService {

  UserIdentityResponse initiateEmailChange(
      String keycloakSubject,
      UserIdentityEmailChangeRequest request,
      String idempotencyKeyHeader,
      String correlationId);

  default UserIdentityResponse initiateEmailChange(
      String keycloakSubject, UserIdentityEmailChangeRequest request, String correlationId) {
    return initiateEmailChange(keycloakSubject, request, null, correlationId);
  }

  UserIdentityResponse confirmEmailChange(
      String keycloakSubject, String idempotencyKeyHeader, String correlationId);

  default UserIdentityResponse confirmEmailChange(String keycloakSubject, String correlationId) {
    return confirmEmailChange(keycloakSubject, null, correlationId);
  }
}
