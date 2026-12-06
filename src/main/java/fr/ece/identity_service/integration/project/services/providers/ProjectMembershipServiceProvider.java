package fr.ece.identity_service.integration.project.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.project.dtos.request.ContextMembershipVerifyRequest;
import fr.ece.identity_service.integration.project.dtos.response.ContextMembershipVerifyResponse;
import fr.ece.identity_service.integration.project.services.ProjectMembershipService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Client REST résilient vers Project Management Service avec stratégie fail-closed (`503
 * DEPENDENCY_UNAVAILABLE`, `DIR-009`, §6.5).
 */
@Slf4j
@Service
public class ProjectMembershipServiceProvider implements ProjectMembershipService {

  private static final String VERIFY_PATH = "/api/v1/memberships/verify";

  private final RestClient restClient;
  private final AspenOperationsProperties.RetryProperties retryProperties;
  private final MeterRegistry meterRegistry;

  @Autowired
  public ProjectMembershipServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      AspenOperationsProperties operationsProperties,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.projectManagementService().baseUrl(),
            integrationsProperties.projectManagementService().connectionTimeout(),
            integrationsProperties.projectManagementService().readTimeout()),
        operationsProperties.retry(),
        meterRegistry);
  }

  ProjectMembershipServiceProvider(
      RestClient restClient, AspenOperationsProperties.RetryProperties retryProperties) {
    this(restClient, retryProperties, new SimpleMeterRegistry());
  }

  ProjectMembershipServiceProvider(
      RestClient restClient,
      AspenOperationsProperties.RetryProperties retryProperties,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.retryProperties = retryProperties;
    this.meterRegistry = meterRegistry;
  }

  @Override
  public void ensureOrganizationMembership(UUID identityId, UUID organizationId) {
    // Intentionnellement inactif au MVP pour création d'identité (`DEC-OPEN-04`).
  }

  @Override
  public ContextMembershipVerifyResponse verifyContextMembership(
      String requesterSubject, UUID organizationId, UUID projectId, UUID targetIdentityId) {
    if (requesterSubject == null || requesterSubject.isBlank()) {
      throw new ApiException(ErrorCode.PERMISSION_DENIED, "Requester subject is missing");
    }

    ContextMembershipVerifyRequest payload =
        new ContextMembershipVerifyRequest(
            requesterSubject, organizationId, projectId, targetIdentityId);

    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "error";
    try {
      int maxAttempts = retryProperties.maxAttempts();
      long delayMs = retryProperties.initialInterval();

      for (int attempt = 1; attempt <= maxAttempts; attempt++) {
        try {
          ContextMembershipVerifyResponse response =
              restClient
                  .post()
                  .uri(VERIFY_PATH)
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(payload)
                  .retrieve()
                  .body(ContextMembershipVerifyResponse.class);
          if (response == null || response.member() == null) {
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE,
                "PM service returned an empty membership response");
          }
          outcome = response.isMember() ? "allowed" : "denied";
          return response;
        } catch (RestClientResponseException ex) {
          int status = ex.getStatusCode().value();
          boolean transientError = status == 429 || status >= 500;
          if (!transientError || attempt == maxAttempts) {
            log.warn(
                "PM service error organizationId={} projectId={} status={} attempt={}/{}",
                organizationId,
                projectId,
                status,
                attempt,
                maxAttempts);
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Project management service unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        } catch (ResourceAccessException ex) {
          if (attempt == maxAttempts) {
            log.warn(
                "PM service unreachable organizationId={} projectId={} attempt={}/{} reason={}",
                organizationId,
                projectId,
                attempt,
                maxAttempts,
                ex.getClass().getSimpleName());
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Project management service unavailable", ex);
          }
          sleepBackoff(delayMs);
          delayMs = Math.round(delayMs * retryProperties.multiplier());
        }
      }
      throw new ApiException(
          ErrorCode.DEPENDENCY_UNAVAILABLE, "Project management service unavailable");
    } finally {
      sample.stop(meterRegistry.timer("aspen.project.calls", "outcome", outcome));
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
          ErrorCode.DEPENDENCY_UNAVAILABLE, "PM service check interrupted", interrupted);
    }
  }
}
