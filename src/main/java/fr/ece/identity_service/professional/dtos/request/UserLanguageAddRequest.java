package fr.ece.identity_service.professional.dtos.request;

import fr.ece.identity_service.enums.LanguageProficiency;
import fr.ece.identity_service.enums.VisibilityLevel;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Ajout d'une langue maîtrisée issue du catalogue ISO-639 (`PRO-008`). */
public record UserLanguageAddRequest(
    UUID languageId,
    @Size(max = 16) String isoCode,
    @NotNull LanguageProficiency proficiency,
    VisibilityLevel visibility) {}
