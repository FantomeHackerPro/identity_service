package fr.ece.security_service.keycloak.services;

import fr.ece.security_service.keycloak.dtos.request.KeycloakCreateUserRequest;
import fr.ece.security_service.keycloak.dtos.response.KeycloakUserRepresentation;
import java.util.Optional;
import java.util.UUID;

/** Contrat d'accès à Keycloak Admin API pour le module {@code keycloak}. */
public interface KeycloakAdminService {

  String createUser(KeycloakCreateUserRequest request);

  Optional<KeycloakUserRepresentation> findByAspenIdentityId(UUID aspenIdentityId);

  Optional<KeycloakUserRepresentation> findByEmail(String normalizedEmail);

  Optional<KeycloakUserRepresentation> findById(String keycloakUserId);

  void sendVerifyEmail(String keycloakUserId);

  void initiateEmailChange(String keycloakUserId, String newEmail);

  void setUserEnabled(String keycloakUserId, boolean enabled);

  void revokeSessions(String keycloakUserId);
}
