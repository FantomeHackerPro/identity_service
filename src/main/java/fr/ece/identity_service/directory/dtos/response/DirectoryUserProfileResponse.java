package fr.ece.identity_service.directory.dtos.response;

import fr.ece.identity_service.enums.AccountStatus;
import java.util.UUID;

/**
 * Profil annuaire détaillé composé et filtré par visibilité (`GET /api/v1/directory/users/{id}`).
 */
public record DirectoryUserProfileResponse(
    UUID userId,
    String firstName,
    String lastName,
    String displayName,
    AccountStatus status,
    String email,
    String phoneNumber,
    UUID avatarFileId,
    DirectoryProfessionalProfileResponse professionalProfile,
    boolean partialDueToDependencyDegradation) {}
