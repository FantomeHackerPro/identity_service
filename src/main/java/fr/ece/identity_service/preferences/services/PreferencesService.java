package fr.ece.identity_service.preferences.services;

import fr.ece.identity_service.enums.VisibilityFieldKey;
import fr.ece.identity_service.enums.VisibilityLevel;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPatchRequest;
import fr.ece.identity_service.preferences.dtos.request.UserFieldVisibilityPutRequest;
import fr.ece.identity_service.preferences.dtos.request.UserPreferencesUpdateRequest;
import fr.ece.identity_service.preferences.dtos.response.UserFieldVisibilityResponse;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesAdminViewResponse;
import fr.ece.identity_service.preferences.dtos.response.UserPreferencesResponse;
import fr.ece.identity_service.preferences.dtos.response.VisibilityMapResponse;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Contrat métier du module {@code preferences} (`PRE-001`..`PRE-014`). */
public interface PreferencesService {

  UserPreferencesResponse getMyPreferences(String keycloakSubject);

  UserPreferencesResponse updateMyPreferences(
      String keycloakSubject, UserPreferencesUpdateRequest request, String correlationId);

  VisibilityMapResponse getMyVisibility(String keycloakSubject);

  VisibilityMapResponse replaceMyVisibility(
      String keycloakSubject, UserFieldVisibilityPutRequest request, String correlationId);

  UserFieldVisibilityResponse patchMyFieldVisibility(
      String keycloakSubject,
      String fieldKey,
      UserFieldVisibilityPatchRequest request,
      String correlationId);

  UserPreferencesAdminViewResponse getUserPreferencesForAdmin(
      UUID targetUserId, String actorSubject, String correlationId);

  /** Résout la table complète de visibilité d'un utilisateur (repli `PRIVATE`, `PRE-010`). */
  Map<VisibilityFieldKey, VisibilityLevel> getEffectiveVisibilityMap(UUID userIdentityId);

  /** Chargement ensembliste des visibilités pour éviter le N+1 en I11 (`directory`, C3). */
  Map<UUID, Map<VisibilityFieldKey, VisibilityLevel>> getEffectiveVisibilityMaps(
      Collection<UUID> userIdentityIds);
}
