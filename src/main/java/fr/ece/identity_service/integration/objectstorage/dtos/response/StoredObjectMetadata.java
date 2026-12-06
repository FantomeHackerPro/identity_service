package fr.ece.identity_service.integration.objectstorage.dtos.response;

/** Métadonnées réelles constatées dans Object Storage après upload (`STO-004`). */
public record StoredObjectMetadata(
    Boolean exists, String detectedContentType, Long sizeBytes, String checksum) {

  public boolean objectExists() {
    return Boolean.TRUE.equals(exists);
  }
}
