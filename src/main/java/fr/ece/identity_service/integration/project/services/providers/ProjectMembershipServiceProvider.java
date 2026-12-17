package fr.ece.identity_service.integration.project.services.providers;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.CorrelationIdPropagationInterceptor;
import fr.ece.identity_service.configs.web.OutboundAuthInterceptor;
import fr.ece.identity_service.configs.web.OutboundCallExecutor;
import fr.ece.identity_service.configs.web.OutboundCallExecutorProvider;
import fr.ece.identity_service.configs.web.OutboundFailurePolicies;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.project.dtos.request.ContextMembershipVerifyRequest;
import fr.ece.identity_service.integration.project.dtos.response.ContextMembershipVerifyResponse;
import fr.ece.identity_service.integration.project.services.ProjectMembershipService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Client REST résilient vers Project Management Service via l'exécuteur outbound mutualisé
 * (timeouts, retries bornés, bulkhead, circuit breaker) avec stratégie fail-closed ({@code 503
 * DEPENDENCY_UNAVAILABLE}).
 */
@Service
public class ProjectMembershipServiceProvider implements ProjectMembershipService {

  private static final String VERIFY_PATH = "/api/v1/memberships/verify";

  private final RestClient restClient;
  private final OutboundCallExecutor outboundCallExecutor;
  private final MeterRegistry meterRegistry;

  @Autowired
  public ProjectMembershipServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      OutboundAuthInterceptor outboundAuthInterceptor,
      OutboundCallExecutor outboundCallExecutor,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.projectManagementService().baseUrl(),
            integrationsProperties.projectManagementService().connectionTimeout(),
            integrationsProperties.projectManagementService().readTimeout(),
            List.of(outboundAuthInterceptor, new CorrelationIdPropagationInterceptor())),
        outboundCallExecutor,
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
    this(
        restClient,
        new OutboundCallExecutorProvider(
            new AspenOperationsProperties(retryProperties, null), Clock.systemUTC(), meterRegistry),
        meterRegistry);
  }

  private ProjectMembershipServiceProvider(
      RestClient restClient,
      OutboundCallExecutor outboundCallExecutor,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.outboundCallExecutor = outboundCallExecutor;
    this.meterRegistry = meterRegistry;
  }

  @Override
  public void ensureOrganizationMembership(UUID identityId, UUID organizationId) {
    // Intentionnellement inactif pour la création d'identité.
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
      ContextMembershipVerifyResponse response =
          outboundCallExecutor.execute(
              "project-management",
              "verify_context_membership",
              () -> {
                ContextMembershipVerifyResponse body =
                    restClient
                        .post()
                        .uri(VERIFY_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payload)
                        .retrieve()
                        .body(ContextMembershipVerifyResponse.class);
                if (body == null || body.member() == null) {
                  throw new ApiException(
                      ErrorCode.DEPENDENCY_UNAVAILABLE,
                      "PM service returned an empty membership response");
                }
                return body;
              },
              OutboundFailurePolicies.standard("Project management service unavailable"));
      outcome = response.isMember() ? "allowed" : "denied";
      return response;
    } finally {
      sample.stop(meterRegistry.timer("aspen.project.calls", "outcome", outcome));
    }
  }
}
