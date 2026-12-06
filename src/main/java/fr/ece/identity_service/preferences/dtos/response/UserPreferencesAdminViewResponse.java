package fr.ece.identity_service.preferences.dtos.response;

/**
 * Vue administrative combinée des préférences et règles de visibilité d'un utilisateur (`PRE-013`).
 */
public record UserPreferencesAdminViewResponse(
    UserPreferencesResponse preferences, VisibilityMapResponse visibility) {}
