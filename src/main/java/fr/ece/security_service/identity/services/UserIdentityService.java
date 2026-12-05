package fr.ece.security_service.identity.services;

import fr.ece.security_service.configs.web.PageResponse;
import fr.ece.security_service.enums.AccountStatus;
import fr.ece.security_service.enums.AccountType;
import fr.ece.security_service.identity.dtos.request.UserIdentityCreateRequest;
import fr.ece.security_service.identity.dtos.request.UserIdentityUpdateRequest;
import fr.ece.security_service.identity.dtos.response.UserIdentityAccountView;
import fr.ece.security_service.identity.dtos.response.UserIdentityResponse;
import java.time.Instant;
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

  /** Retourne la vue interne (avec {@code keycloakUserId}) destinée au module {@code account}. */
  UserIdentityAccountView getAccountViewById(UUID identityId);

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

  /**
   * Applique le changement d'email une fois la nouvelle adresse vérifiée dans Keycloak
   * (`DEC-OPEN-05`).
   */
  UserIdentityResponse applyVerifiedEmailChange(UUID identityId, String normalizedNewEmail);

  /** Indique si le sujet Keycloak correspond à un compte local non {@code ACTIVE}. */
  boolean isAccountBlockedBySubject(String keycloakUserId);
}
