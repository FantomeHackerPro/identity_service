package fr.ece.identity_service.configs;

import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.web.CorrelationIdPropagationInterceptor;
import fr.ece.identity_service.configs.web.OutboundAuthInterceptor;
import fr.ece.identity_service.configs.web.OutboundCallExecutor;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.configs.web.ServiceTokenService;
import fr.ece.identity_service.configs.web.ServiceTokenServiceProvider;
import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Configuration de l'authentification sortante interservices ({@code ASP-ID-INC-06-001/06-002}).
 *
 * <p>Le service de jetons techniques utilise son propre {@link RestClient} vers Keycloak et un
 * client {@code client_credentials} dédié ({@code aspen.integrations.service-auth.*}), distinct du
 * client d'administration Keycloak ({@code aspen.integrations.keycloak.admin.*}).
 */
@Configuration
public class OutboundServiceAuthConfiguration {

  @Bean
  public ServiceTokenService serviceTokenService(
      AspenIntegrationsProperties integrationsProperties,
      Clock clock,
      OutboundCallExecutor outboundCallExecutor) {
    RestClient keycloakClient =
        RestClientSupport.buildRestClient(
            integrationsProperties.keycloak().baseUrl(),
            integrationsProperties.keycloak().connectionTimeout(),
            integrationsProperties.keycloak().readTimeout(),
            List.of(new CorrelationIdPropagationInterceptor()));
    return new ServiceTokenServiceProvider(
        keycloakClient,
        integrationsProperties.keycloak(),
        integrationsProperties.serviceAuth(),
        clock,
        outboundCallExecutor);
  }

  @Bean
  public OutboundAuthInterceptor outboundAuthInterceptor(ServiceTokenService serviceTokenService) {
    return new OutboundAuthInterceptor(serviceTokenService);
  }
}
