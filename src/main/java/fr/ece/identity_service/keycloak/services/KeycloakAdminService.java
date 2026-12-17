package fr.ece.identity_service.keycloak.services;

import fr.ece.identity_service.keycloak.dtos.request.KeycloakCreateUserRequest;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakAdminEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Contrat d'accès à Keycloak Admin API pour le module {@code keycloak}. */
public interface KeycloakAdminService {

  String createUser(KeycloakCreateUserRequest request);

  Optional<KeycloakUserRepresentation> findByAspenIdentityId(UUID aspenIdentityId);

  Optional<KeycloakUserRepresentation> findByEmail(String normalizedEmail);

  Optional<KeycloakUserRepresentation> findById(String keycloakUserId);

  void sendVerifyEmail(String keycloakUserId);

  /**
   * Déclenche l'email « execute actions » Keycloak (ex. {@code VERIFY_EMAIL} + {@code
   * UPDATE_PASSWORD}) avec une durée de validité du lien exprimée en secondes ({@code lifespan}).
   */
  void executeActionsEmail(String keycloakUserId, List<String> actions, long lifespanSeconds);

  void initiateEmailChange(String keycloakUserId, String newEmail);

  void setUserEnabled(String keycloakUserId, boolean enabled);

  /**
   * Réplique les noms d'affichage vers Keycloak ({@code ASP-ID-INC-08-008}, {@code LOT-ID-08}) :
   * {@code PUT /admin/realms/{realm}/users/{id}} avec {@code firstName}/{@code lastName}. {@code
   * null} ou blanc laisse le champ Keycloak inchangé.
   */
  void updateUserProfile(String keycloakUserId, String firstName, String lastName);

  /**
   * Réplique les champs de compte vers Keycloak ({@code ASP-ID-INC-11-007/013}, {@code LOT-ID-11}
   * réconciliation) : {@code PUT /admin/realms/{realm}/users/{id}} avec {@code username}/{@code
   * email}. {@code null} ou blanc laisse le champ Keycloak inchangé. Réservé aux corrections
   * autorisées (jamais appelé automatiquement sur email/username — {@code HUMAN_REVIEW}).
   */
  void updateUserAccountFields(String keycloakUserId, String username, String email);

  /**
   * Fusionne des attributs sur l'utilisateur Keycloak sans écraser les autres. Une valeur nulle ou
   * vide dans {@code attributes} retire la clé correspondante.
   */
  void updateUserAttributes(String keycloakUserId, Map<String, List<String>> attributes);

  void revokeSessions(String keycloakUserId);

  /** Liste les sessions actives d'un utilisateur dans Keycloak Admin API. */
  List<KeycloakUserSessionRepresentation> listUserSessions(String keycloakUserId);

  /**
   * Révoque une session individuelle côté Keycloak.
   *
   * @return {@code true} si la session existait et a été révoquée, {@code false} si déjà absente
   *     ({@code 404}).
   */
  boolean revokeSession(String keycloakSessionId);

  /**
   * Compte les utilisateurs du realm via {@code GET /admin/realms/{realm}/users/count}. Utilisé par
   * la réconciliation anti-résurrection ({@code ASP-ID-INC-20-054}) pour détecter des comptes
   * présents côté Keycloak sans identité locale correspondante.
   */
  long countRealmUsers();

  /** Interroge les événements utilisateur Keycloak Admin API. */
  List<KeycloakUserEventRepresentation> listUserEvents(
      LocalDate dateFrom, LocalDate dateTo, int first, int max);

  /**
   * Interroge les événements d'administration Keycloak Admin API ({@code /admin-events}) :
   * opérations privilégiées (logout global, suppression utilisateur/session) invisibles aux
   * événements utilisateur.
   */
  List<KeycloakAdminEventRepresentation> listAdminEvents(
      LocalDate dateFrom, LocalDate dateTo, int first, int max);
}
