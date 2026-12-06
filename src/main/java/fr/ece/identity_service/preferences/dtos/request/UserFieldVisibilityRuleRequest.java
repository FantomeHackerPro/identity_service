package fr.ece.identity_service.preferences.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Règle unitaire champ → niveau de visibilité dans un remplacement complet (`PUT`). */
public record UserFieldVisibilityRuleRequest(
    @NotBlank @Size(max = 64) String fieldKey, @NotBlank @Size(max = 20) String visibility) {}
