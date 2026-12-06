package fr.ece.identity_service.keycloak.services;

import fr.ece.identity_service.keycloak.dtos.request.KeycloakCreateUserRequest;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import java.time.LocalDate;
import java.util.List;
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

  /** Liste les sessions actives d'un utilisateur dans Keycloak Admin API (`SES-001`). */
  List<KeycloakUserSessionRepresentation> listUserSessions(String keycloakUserId);

  /**
   * Révoque une session individuelle côté Keycloak (`SES-005`, `SES-007`).
   *
   * @return {@code true} si la session existait et a été révoquée, {@code false} si déjà absente
   *     ({@code 404}).
   */
  boolean revokeSession(String keycloakSessionId);

  /** Interroge les événements utilisateur Keycloak Admin API (`SES-008`, `DEC-SES-01`). */
  List<KeycloakUserEventRepresentation> listUserEvents(
      LocalDate dateFrom, LocalDate dateTo, int first, int max);
}
