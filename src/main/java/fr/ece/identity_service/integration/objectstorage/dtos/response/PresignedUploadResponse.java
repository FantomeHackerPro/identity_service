package fr.ece.identity_service.integration.objectstorage.dtos.response;

import java.time.Instant;
import java.util.Map;

/** Réponse d'URL pré-signée d'upload retournée par Object Storage (`STO-005`). */
public record PresignedUploadResponse(
    String uploadUrl, Instant expiresAt, Map<String, String> requiredHeaders) {}
