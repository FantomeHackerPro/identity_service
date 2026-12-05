package fr.ece.security_service.account.services;

import fr.ece.security_service.identity.dtos.request.UserIdentityEmailChangeRequest;
import fr.ece.security_service.identity.dtos.response.UserIdentityResponse;

/** Contrat d'orchestration du changement d'email via Keycloak (`IDM-FR-012`, `DEC-OPEN-05`). */
public interface EmailChangeService {

  UserIdentityResponse initiateEmailChange(
      String keycloakSubject, UserIdentityEmailChangeRequest request, String correlationId);

  UserIdentityResponse confirmEmailChange(String keycloakSubject, String correlationId);
}
