package fr.ece.identity_service.storage.dtos.response;

import java.time.Instant;
import java.util.Map;

/** Réponse d'initialisation d'upload retournant l'URL pré-signée temporaire sans `objectKey`. */
public record ProfileFileUploadInitResponse(
    ProfileFileResponse file,
    String uploadUrl,
    Instant uploadExpiresAt,
    Map<String, String> requiredHeaders) {}
