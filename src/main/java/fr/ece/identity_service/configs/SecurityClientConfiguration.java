package fr.ece.identity_service.configs;

import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.web.BearerTokenPropagationInterceptor;
import fr.ece.identity_service.configs.web.CorrelationIdPropagationInterceptor;
import fr.ece.identity_service.configs.web.RestClientSupport;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Configuration du client REST dédié à ASPEN Security Service (PRD d'intégration §14, SEC-INT-F-001
 * / NF-003 / NF-005) : URL externe, timeouts explicites, propagation du JWT utilisateur et du
 * correlationId.
 *
 * <p>Le transport est en HTTPS hors environnement local (uniforme avec l'URL configurée) ; les URLs
 * {@code localhost} sont des paramètres de développement uniquement.
 */
@Configuration
public class SecurityClientConfiguration {

  /** Nom du bean {@link RestClient} dédié à Security Service. */
  public static final String SECURITY_SERVICE_REST_CLIENT = "securityServiceRestClient";

  @Bean(SECURITY_SERVICE_REST_CLIENT)
  public RestClient securityServiceRestClient(AspenIntegrationsProperties integrationsProperties) {
    AspenIntegrationsProperties.ServiceEndpointProperties endpoint =
        integrationsProperties.securityService();
    return RestClientSupport.buildRestClient(
        endpoint.baseUrl(),
        endpoint.connectionTimeout(),
        endpoint.readTimeout(),
        List.of(
            new BearerTokenPropagationInterceptor(), new CorrelationIdPropagationInterceptor()));
  }
}
