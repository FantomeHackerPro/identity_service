package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.LanguageProficiency;
import fr.ece.identity_service.enums.VisibilityLevel;

/** Modification partielle ou archivage d'une langue utilisateur (`PRO-008`, `PRO-014`). */
public record UserLanguageUpdateRequest(
    LanguageProficiency proficiency, VisibilityLevel visibility, Boolean archived) {}
