package fr.ece.identity_service.storage.dtos.response;

import fr.ece.identity_service.enums.ProfileFileCategory;
import fr.ece.identity_service.enums.ProfileFileStatus;
import fr.ece.identity_service.enums.VisibilityLevel;
import java.time.Instant;
import java.util.UUID;

/**
 * Métadonnées publiques d'un fichier de profil (`STO-003`). {@code objectKey} est volontairement
 * exclu (`STO-006`).
 */
public record ProfileFileResponse(
    UUID id,
    UUID userId,
    ProfileFileCategory category,
    String originalFileName,
    String contentType,
    long sizeBytes,
    String checksum,
    ProfileFileStatus status,
    VisibilityLevel visibility,
    Instant createdAt,
    Instant updatedAt) {}
