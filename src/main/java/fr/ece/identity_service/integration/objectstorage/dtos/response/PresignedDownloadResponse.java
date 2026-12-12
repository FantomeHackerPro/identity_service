package fr.ece.identity_service.integration.objectstorage.dtos.response;

import java.time.Instant;

/** Réponse d'URL pré-signée temporaire de téléchargement. */
public record PresignedDownloadResponse(String downloadUrl, Instant expiresAt) {}
