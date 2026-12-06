package fr.ece.identity_service.storage.dtos.request;

import jakarta.validation.constraints.Size;

/**
 * Requête optionnelle de finalisation d'upload (`POST /api/v1/profile-files/{fileId}/complete`).
 */
public record ProfileFileCompleteRequest(@Size(max = 128) String expectedChecksum) {}
