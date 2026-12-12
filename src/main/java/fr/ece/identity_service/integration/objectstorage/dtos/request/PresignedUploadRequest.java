package fr.ece.identity_service.integration.objectstorage.dtos.request;

/** Requête de génération d'URL pré-signée de dépôt auprès d'Object Storage. */
public record PresignedUploadRequest(
    String objectKey, String contentType, long maxSizeBytes, long expiresInSeconds) {}
