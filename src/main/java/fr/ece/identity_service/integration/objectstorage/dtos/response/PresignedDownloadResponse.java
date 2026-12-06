package fr.ece.identity_service.integration.objectstorage.dtos.response;

import java.time.Instant;

/** Réponse d'URL pré-signée temporaire de téléchargement (`STO-007`). */
public record PresignedDownloadResponse(String downloadUrl, Instant expiresAt) {}
