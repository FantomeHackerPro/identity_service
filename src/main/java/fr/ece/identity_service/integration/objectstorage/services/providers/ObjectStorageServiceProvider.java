package fr.ece.identity_service.integration.objectstorage.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.CorrelationIdPropagationInterceptor;
import fr.ece.identity_service.configs.web.OutboundAuthInterceptor;
import fr.ece.identity_service.configs.web.OutboundCallExecutor;
import fr.ece.identity_service.configs.web.OutboundCallExecutorProvider;
import fr.ece.identity_service.configs.web.OutboundFailurePolicies;
import fr.ece.identity_service.configs.web.OutboundFailurePolicy;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.objectstorage.dtos.request.PresignedUploadRequest;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedDownloadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedUploadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.StoredObjectMetadata;
import fr.ece.identity_service.integration.objectstorage.services.ObjectStorageService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Client REST résilient vers Object Storage via l'exécuteur outbound mutualisé (timeouts, retries
 * bornés, bulkhead, circuit breaker) avec zéro exposition de clé interne ou d'URL pré-signée dans
 * les logs.
 */
@Service
public class ObjectStorageServiceProvider implements ObjectStorageService {

  private final RestClient restClient;
  private final OutboundCallExecutor outboundCallExecutor;
  private final MeterRegistry meterRegistry;

  @Autowired
  public ObjectStorageServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      OutboundAuthInterceptor outboundAuthInterceptor,
      OutboundCallExecutor outboundCallExecutor,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.objectStorage().baseUrl(),
            integrationsProperties.objectStorage().connectionTimeout(),
            integrationsProperties.objectStorage().readTimeout(),
            List.of(outboundAuthInterceptor, new CorrelationIdPropagationInterceptor())),
        outboundCallExecutor,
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
    this(
        restClient,
        new OutboundCallExecutorProvider(
            new AspenOperationsProperties(retryProperties, null), Clock.systemUTC(), meterRegistry),
        meterRegistry);
  }

  private ObjectStorageServiceProvider(
      RestClient restClient,
      OutboundCallExecutor outboundCallExecutor,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.outboundCallExecutor = outboundCallExecutor;
    this.meterRegistry = meterRegistry;
  }

  @Override
  public PresignedUploadResponse createPresignedUpload(PresignedUploadRequest request) {
    PresignedUploadResponse response =
        execute(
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
          execute(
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
        execute(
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
    execute(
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

  private <T> T execute(String operation, Supplier<T> action) {
    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "error";
    try {
      T result =
          outboundCallExecutor.execute(
              "object-storage", operation, action, objectStoragePolicy(operation));
      outcome = "success";
      return result;
    } catch (ApiException ex) {
      if (ex.getErrorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
        outcome = "not_found";
      }
      throw ex;
    } finally {
      sample.stop(
          meterRegistry.timer(
              "aspen.objectstorage.calls", "operation", operation, "outcome", outcome));
    }
  }

  private static OutboundFailurePolicy objectStoragePolicy(String operation) {
    return new OutboundFailurePolicy() {
      @Override
      public boolean isRetryable(Throwable failure) {
        return OutboundFailurePolicies.isTransient(failure);
      }

      @Override
      public RuntimeException mapFailure(Throwable failure) {
        if (failure instanceof ApiException apiException) {
          return apiException;
        }
        if ("inspect_metadata".equals(operation)
            && failure instanceof RestClientResponseException responseException
            && responseException.getStatusCode().value() == 404) {
          return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Stored object not found", failure);
        }
        return new ApiException(
            ErrorCode.DEPENDENCY_UNAVAILABLE, "Object storage unavailable", failure);
      }
    };
  }
}
