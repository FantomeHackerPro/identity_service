package fr.ece.identity_service.directory.dtos.response;

import fr.ece.identity_service.enums.AccountStatus;
import fr.ece.identity_service.enums.AvailabilityStatus;
import java.util.List;
import java.util.UUID;

/** Résumé filtré d'un utilisateur retourné dans les résultats de recherche annuaire. */
public record DirectoryUserSummaryResponse(
    UUID userId,
    String firstName,
    String lastName,
    String displayName,
    AccountStatus status,
    String email,
    String headline,
    String city,
    String country,
    UUID avatarFileId,
    AvailabilityStatus availabilityStatus,
    List<String> visibleSkillCodes,
    List<String> visibleLanguageIsoCodes,
    boolean verifiedCertificationPresent) {}
