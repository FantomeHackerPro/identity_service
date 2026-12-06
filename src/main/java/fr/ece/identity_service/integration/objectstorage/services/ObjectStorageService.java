package fr.ece.identity_service.integration.objectstorage.services;

import fr.ece.identity_service.integration.objectstorage.dtos.request.PresignedUploadRequest;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedDownloadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedUploadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.StoredObjectMetadata;

/** Interface vers le service externe Object Storage (`DEC-STO-01`, aucun binaire en base). */
public interface ObjectStorageService {

  PresignedUploadResponse createPresignedUpload(PresignedUploadRequest request);

  StoredObjectMetadata inspectUploadedObject(String objectKey);

  PresignedDownloadResponse createPresignedDownload(String objectKey, long expiresInSeconds);

  void deleteObject(String objectKey);
}
