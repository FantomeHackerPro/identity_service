package fr.ece.identity_service.integration.objectstorage.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.objectstorage.dtos.request.PresignedUploadRequest;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedDownloadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedUploadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.StoredObjectMetadata;
import fr.ece.identity_service.integration.objectstorage.services.ObjectStorageService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Client REST résilient vers Object Storage avec timeouts explicites, retries bornés sur erreurs
 * transitoires et zéro exposition de clé interne ou d'URL pré-signée dans les logs (`STO-006`).
 */
@Slf4j
@Service
public class ObjectStorageServiceProvider implements ObjectStorageService {

  private final RestClient restClient;
  private final AspenOperationsProperties.RetryProperties retryProperties;
  private final MeterRegistry meterRegistry;

  @Autowired
  public ObjectStorageServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      AspenOperationsProperties operationsProperties,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.objectStorage().baseUrl(),
            integrationsProperties.objectStorage().connectionTimeout(),
            integrationsProperties.objectStorage().readTimeout()),
        operationsProperties.retry(),
        meterRegistry);
  }

  ObjectStorageServiceProvider(
      RestClient restClient, AspenOperationsProperties.RetryProperties retryProperties) {
    this(restClient, retryProperties, new SimpleMeterRegistry());
  }

  ObjectStorageServiceProvider(
      RestClient restClient,
      AspenOperationsProperties.RetryProperties retryProperties,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.retryProperties = retryProperties;
    this.meterRegistry = meterRegistry;
  }

  @Override
  public PresignedUploadResponse createPresignedUpload(PresignedUploadRequest request) {
    PresignedUploadResponse response =
        executeWithRetry(
            "presigned_upload",
            () ->
                restClient
                    .post()
                    .uri("/api/v1/objects/presigned-upload")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(PresignedUploadResponse.class));
    if (response == null || response.uploadUrl() == null || response.uploadUrl().isBlank()) {
      throw new ApiException(
          ErrorCode.DEPENDENCY_UNAVAILABLE,
          "Object storage returned an empty presigned upload URL");
    }
    return response;
  }

  @Override
  public StoredObjectMetadata inspectUploadedObject(String objectKey) {
    try {
      StoredObjectMetadata metadata =
          executeWithRetry(
              "inspect_metadata",
              () ->
                  restClient
                      .get()
                      .uri(
                          uriBuilder ->
                              uriBuilder
                                  .path("/api/v1/objects/metadata")
                                  .queryParam("objectKey", objectKey)
                                  .build())
                      .retrieve()
                      .body(StoredObjectMetadata.class));
      return metadata != null ? metadata : new StoredObjectMetadata(false, null, null, null);
    } catch (ApiException ex) {
      if (ex.getErrorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
        return new StoredObjectMetadata(false, null, null, null);
      }
      throw ex;
    }
  }

  @Override
  public PresignedDownloadResponse createPresignedDownload(
      String objectKey, long expiresInSeconds) {
    PresignedDownloadResponse response =
        executeWithRetry(
            "presigned_download",
            () ->
                restClient
                    .post()
                    .uri("/api/v1/objects/presigned-download")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("objectKey", objectKey, "expiresInSeconds", expiresInSeconds))
                    .retrieve()
                    .body(PresignedDownloadResponse.class));
    if (response == null || response.downloadUrl() == null || response.downloadUrl().isBlank()) {
      throw new ApiException(
          ErrorCode.DEPENDENCY_UNAVAILABLE,
          "Object storage returned an empty presigned download URL");
    }
    return response;
  }

  @Override
  public void deleteObject(String objectKey) {
    executeWithRetry(
        "delete_object",
        () -> {
          restClient
              .delete()
              .uri(
                  uriBuilder ->
                      uriBuilder.path("/api/v1/objects").queryParam("objectKey", objectKey).build())
              .retrieve()
              .toBodilessEntity();
          return null;
        });
  }

  private <T> T executeWithRetry(String operation, Supplier<T> action) {
    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "error";
    try {
      int maxAttempts = retryProperties.maxAttempts();
      long delayMs = retryProperties.initialInterval();

      for (int attempt = 1; attempt <= maxAttempts; attempt++) {
        try {
          T result = action.get();
          outcome = "success";
          return result;
        } catch (RestClientResponseException ex) {
          int status = ex.getStatusCode().value();
          if (status == 404 && "inspect_metadata".equals(operation)) {
            outcome = "not_found";
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Stored object not found");
          }
          boolean transientError = status == 429 || status >= 500;
          if (!transientError || attempt == maxAttempts) {
            log.warn(
                "Object storage error operation={} status={} attempt={}/{}",
                operation,
                status,
                attempt,
                maxAttempts);
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Object storage unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        } catch (ResourceAccessException ex) {
          if (attempt == maxAttempts) {
            log.warn(
                "Object storage unreachable operation={} attempt={}/{} reason={}",
                operation,
                attempt,
                maxAttempts,
                ex.getClass().getSimpleName());
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Object storage unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        }
      }
      throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Object storage unavailable");
    } finally {
      sample.stop(
          meterRegistry.timer(
              "aspen.objectstorage.calls", "operation", operation, "outcome", outcome));
    }
  }

  private void sleepBackoff(long delayMs) {
    if (delayMs <= 0) {
      return;
    }
    try {
      Thread.sleep(delayMs);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new ApiException(
          ErrorCode.DEPENDENCY_UNAVAILABLE, "Object storage operation interrupted", interrupted);
    }
  }
}
