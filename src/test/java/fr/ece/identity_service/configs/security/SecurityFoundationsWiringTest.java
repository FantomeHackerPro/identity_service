package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.properties.StartupConfigurationValidator;
import fr.ece.identity_service.configs.web.OutboundAuthInterceptor;
import fr.ece.identity_service.configs.web.OutboundCallExecutor;
import fr.ece.identity_service.configs.web.ServiceTokenService;
import fr.ece.identity_service.integration.security.services.AuthorizationService;
import fr.ece.identity_service.integration.security.services.SecurityDecisionService;
import fr.ece.identity_service.integration.security.services.SecurityServiceClient;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestClient;

/**
 * Non-régression des fondations de sécurité {@code INC-01} ({@code WP-ID-012}) : le contexte
 * applicatif complet démarre (validateur de configuration, chaîne JWT, {@code ddl-auto=validate})
 * et chaque brique de sécurité livrée par {@code WP-ID-002..011} est câblée.
 */
@SpringBootTest
class SecurityFoundationsWiringTest extends AbstractPostgresIntegrationTest {

  @Autowired private ApplicationContext context;

  @Test
  void inc01SecurityFoundationBeansMustBeWired() {
    assertThat(context.getBean(JwtDecoder.class)).isNotNull();
    assertThat(context.getBean(SecurityFilterChain.class)).isNotNull();
    assertThat(context.getBean("securityDecisionService", SecurityDecisionService.class))
        .isNotNull();
    assertThat(context.getBean(AuthorizationService.class)).isNotNull();
    assertThat(context.getBean(SecurityServiceClient.class)).isNotNull();
    assertThat(context.getBean(KeycloakAdminService.class)).isNotNull();
    assertThat(context.getBean(ActiveAccountChecker.class)).isNotNull();
    assertThat(context.getBean(StartupConfigurationValidator.class)).isNotNull();
    assertThat(context.getBean(OutboundCallExecutor.class)).isNotNull();
    assertThat(context.getBean(ServiceTokenService.class)).isNotNull();
    assertThat(context.getBean(OutboundAuthInterceptor.class)).isNotNull();
    assertThat(context.getBean("securityServiceRestClient", RestClient.class)).isNotNull();
  }
}
