package fr.ece.identity_service.preferences.dtos.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Requête de remplacement complet des règles de visibilité (`PUT
 * /api/v1/preferences/me/visibility`).
 */
public record UserFieldVisibilityPutRequest(
    @NotNull @Valid List<UserFieldVisibilityRuleRequest> rules) {}
