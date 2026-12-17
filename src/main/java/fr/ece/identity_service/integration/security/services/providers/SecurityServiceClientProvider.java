package fr.ece.identity_service.integration.security.services.providers;

import fr.ece.identity_service.configs.SecurityClientConfiguration;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.OutboundCallExecutor;
import fr.ece.identity_service.configs.web.OutboundCallExecutorProvider;
import fr.ece.identity_service.configs.web.OutboundFailurePolicies;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.identity_service.integration.security.dtos.response.AuthorizationDecisionResponse;
import fr.ece.identity_service.integration.security.services.SecurityServiceClient;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Implémentation HTTP de {@link SecurityServiceClient} : appel de {@code POST
 * /api/v1/authorization/decisions} via l'exécuteur outbound mutualisé (timeouts explicites, retries
 * bornés sur erreurs transitoires, bulkhead et circuit breaker fail closed).
 *
 * <p>L'évaluation d'une décision est traitée comme une opération idempotente (lecture) : les
 * retries bornés par {@code aspen.operations.retry.*} s'appliquent uniquement aux erreurs
 * transitoires ({@code 429}, {@code 5xx}, erreur réseau). Aucun cache des décisions.
 */
@Service
public class SecurityServiceClientProvider implements SecurityServiceClient {

  static final String DECISIONS_PATH = "/api/v1/authorization/decisions";

  private final RestClient restClient;
  private final OutboundCallExecutor outboundCallExecutor;

  @Autowired
  public SecurityServiceClientProvider(
      @Qualifier(SecurityClientConfiguration.SECURITY_SERVICE_REST_CLIENT) RestClient restClient,
      AspenOperationsProperties operationsProperties,
      OutboundCallExecutor outboundCallExecutor) {
    this(restClient, outboundCallExecutor);
  }

  SecurityServiceClientProvider(
      RestClient restClient, AspenOperationsProperties.RetryProperties retryProperties) {
    this(restClient, retryProperties, new SimpleMeterRegistry());
  }

  SecurityServiceClientProvider(
      RestClient restClient,
      AspenOperationsProperties.RetryProperties retryProperties,
      MeterRegistry meterRegistry) {
    this(
        restClient,
        new OutboundCallExecutorProvider(
            new AspenOperationsProperties(retryProperties, null),
            Clock.systemUTC(),
            meterRegistry));
  }

  private SecurityServiceClientProvider(RestClient restClient, OutboundCallExecutor executor) {
    this.restClient = restClient;
    this.outboundCallExecutor = executor;
  }

  @Override
  public AuthorizationDecisionResponse decide(AuthorizationDecisionRequest request) {
    return outboundCallExecutor.execute(
        "security-service",
        "authorization_decision",
        () -> {
          AuthorizationDecisionResponse response =
              restClient
                  .post()
                  .uri(DECISIONS_PATH)
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(request)
                  .retrieve()
                  .body(AuthorizationDecisionResponse.class);
          if (response == null) {
            // Réponse vide : fail closed, jamais d'autorisation par défaut.
            throw new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service returned an empty decision");
          }
          return response;
        },
        OutboundFailurePolicies.standard("Security service unavailable"));
  }
}
