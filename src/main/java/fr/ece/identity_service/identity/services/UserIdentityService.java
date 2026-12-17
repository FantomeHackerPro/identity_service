package fr.ece.identity_service.identity.services;

import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AccountType;
import fr.ece.identity_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.identity_service.identity.dtos.request.UserIdentityUpdateRequest;
import fr.ece.identity_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Contrat métier du module {@code identity}. */
public interface UserIdentityService {

  /**
   * Crée localement une identité ASPEN en statut {@code PENDING_VERIFICATION} après normalisation
   * et vérification d'unicité de l'email.
   */
  UserIdentityResponse create(UserIdentityCreateRequest request);

  /** Retourne le profil de l'utilisateur authentifié à partir du claim {@code sub} Keycloak. */
  UserIdentityResponse getByKeycloakSubject(String keycloakUserId);

  /** Met à jour les champs personnels autorisés (prénom, nom, téléphone) du profil authentifié. */
  UserIdentityResponse updateProfileByKeycloakSubject(
      String keycloakUserId, UserIdentityUpdateRequest request);

  /** Retourne la vue publique d'une identité par son UUID ASPEN. */
  UserIdentityResponse getById(UUID identityId);

  /** Recherche paginée et filtrée d'identités pour l'administration (taille bornée serveur). */
  PageResponse<UserIdentityResponse> searchIdentities(
      AccountStatus status,
      AccountType accountType,
      String emailQuery,
      int page,
      int size,
      String sortParam);

  /** Recherche filtrée et paginée destinée à l'annuaire {@code directory}. */
  PageResponse<UserIdentityResponse> searchDirectoryIdentities(
      String nameQuery,
      String normalizedExactEmail,
      Set<AccountStatus> allowedStatuses,
      Collection<UUID> restrictedIdentityIds,
      int page,
      int size,
      String sortParam);

  /** Retourne la vue interne (avec {@code keycloakUserId}) destinée au module {@code account}. */
  UserIdentityAccountView getAccountViewById(UUID identityId);

  /**
   * Recherche optionnelle d'une vue interne par identifiant technique Keycloak ({@code sub}), sans
   * restriction de statut.
   */
  Optional<UserIdentityAccountView> findAccountViewByKeycloakSubject(String keycloakUserId);

  /**
   * Recherche optionnelle d'une vue interne par sujet Keycloak ({@code sub}) <em>ou</em> par
   * identifiant métier {@code user_identity.id}, sans restriction de statut. Le sujet Keycloak est
   * essayé en premier ; la forme UUID est ensuite tentée comme identifiant métier (les appels
   * service-à-service peuvent porter l'un ou l'autre selon le mode d'intégration de l'appelant).
   */
  Optional<UserIdentityAccountView> findAccountViewBySubjectOrId(String subject);

  /**
   * Recherche optionnelle d'une vue interne par email normalisé, sans restriction de statut
   * (support de la réinvitation d'un compte existant sans doublon, {@code ASP-ID-INC-07-015}).
   */
  Optional<UserIdentityAccountView> findAccountViewByNormalizedEmail(String normalizedEmail);

  /**
   * Enregistre l'envoi d'un lien d'activation (renvoi sécurisé, {@code ASP-ID-INC-07-013}) en
   * positionnant {@code activationLastSentAt} ; refuse toute identité hors {@code
   * PENDING_VERIFICATION}.
   */
  UserIdentityResponse markActivationSent(UUID identityId);

  /** Retourne l'horodatage du dernier envoi du lien d'activation, s'il existe. */
  Optional<Instant> getActivationLastSentAt(UUID identityId);

  /**
   * Retourne la vue interne d'une identité active par son {@code sub} Keycloak pour le module
   * {@code account} / les coordonnées.
   */
  UserIdentityAccountView getActiveAccountViewByKeycloakSubject(String keycloakUserId);

  /** Indique si un email normalisé est déjà utilisé par une identité existante. */
  boolean existsByNormalizedEmail(String normalizedEmail);

  /** Associe le {@code keycloakUserId} à une identité ASPEN existante. */
  UserIdentityResponse linkKeycloakUserId(UUID identityId, String keycloakUserId);

  /** Passe l'identité de {@code PENDING_VERIFICATION} à {@code ACTIVE} après vérification email. */
  UserIdentityResponse activateAfterEmailVerification(UUID identityId);

  /**
   * Applique une transition administrative de statut en base (incluant SAFE DELETE vers {@code
   * DELETED} sans aucune suppression physique).
   */
  UserIdentityResponse applyLifecycleTransition(
      UUID identityId, AccountStatus targetStatus, Instant deletedAt);

  /** Enregistre un nouvel email en attente de vérification sans écraser l'email actif. */
  UserIdentityResponse markPendingEmail(UUID identityId, String normalizedPendingEmail);

  /** Applique le changement d'email une fois la nouvelle adresse vérifiée dans Keycloak. */
  UserIdentityResponse applyVerifiedEmailChange(UUID identityId, String normalizedNewEmail);

  /**
   * Annule une demande de changement d'email en attente (expiration ou abandon) sans toucher à
   * l'email actif ({@code ASP-ID-INC-13-014}).
   */
  void clearPendingEmailChange(UUID identityId);

  /** Indique si le sujet Keycloak correspond à un compte local non {@code ACTIVE}. */
  boolean isAccountBlockedBySubject(String keycloakUserId);
}
