package fr.ece.identity_service.professional.dtos.response;

import fr.ece.identity_service.enums.LanguageProficiency;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.util.UUID;

/** Langue maîtrisée d'un utilisateur (`PRO-008`). */
public record UserLanguageResponse(
    UUID id,
    UUID languageId,
    String isoCode,
    String languageName,
    LanguageProficiency proficiency,
    VisibilityLevel visibility,
    boolean archived,
    Instant createdAt,
    Instant updatedAt) {}
