package fr.ece.identity_service.storage.dtos.response;

import java.time.Instant;
import java.util.UUID;

/** Réponse d'accès temporaire sécurisé en téléchargement (`GET .../download`, `STO-007`). */
public record ProfileFileDownloadResponse(
    UUID fileId,
    String originalFileName,
    String contentType,
    long sizeBytes,
    String downloadUrl,
    Instant expiresAt) {}
