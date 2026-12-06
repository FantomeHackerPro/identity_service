package fr.ece.identity_service.integration.objectstorage.dtos.request;

/** Requête de génération d'URL pré-signée de dépôt auprès d'Object Storage (`DEC-STO-01`). */
public record PresignedUploadRequest(
    String objectKey, String contentType, long maxSizeBytes, long expiresInSeconds) {}
