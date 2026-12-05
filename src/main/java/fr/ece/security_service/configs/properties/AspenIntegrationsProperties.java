package fr.ece.security_service.configs.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés externalisées des intégrations REST (Keycloak, Security Service, PM Service). */
@ConfigurationProperties(prefix = "aspen.integrations")
public record AspenIntegrationsProperties(
    KeycloakProperties keycloak,
    ServiceEndpointProperties securityService,
    ServiceEndpointProperties projectManagementService) {

  private static final int DEFAULT_CONNECT_TIMEOUT_MS = 3000;
  private static final int DEFAULT_READ_TIMEOUT_MS = 5000;

  public AspenIntegrationsProperties {
    keycloak =
        keycloak != null
            ? keycloak
            : new KeycloakProperties(
                "http://localhost:8081",
                "aspen",
                new AdminProperties("", ""),
                DEFAULT_CONNECT_TIMEOUT_MS,
                DEFAULT_READ_TIMEOUT_MS);
    securityService =
        securityService != null
            ? securityService
            : new ServiceEndpointProperties(
                "http://localhost:8082", DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS);
    projectManagementService =
        projectManagementService != null
            ? projectManagementService
            : new ServiceEndpointProperties(
                "http://localhost:8083", DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS);
  }

  public record KeycloakProperties(
      String baseUrl, String realm, AdminProperties admin, int connectionTimeout, int readTimeout) {

    public KeycloakProperties {
      admin = admin != null ? admin : new AdminProperties("", "");
      connectionTimeout = connectionTimeout > 0 ? connectionTimeout : DEFAULT_CONNECT_TIMEOUT_MS;
      readTimeout = readTimeout > 0 ? readTimeout : DEFAULT_READ_TIMEOUT_MS;
    }
  }

  public record AdminProperties(String clientId, String clientSecret) {
    public AdminProperties {
      clientId = clientId != null ? clientId : "";
      clientSecret = clientSecret != null ? clientSecret : "";
    }
  }

  public record ServiceEndpointProperties(String baseUrl, int connectionTimeout, int readTimeout) {
    public ServiceEndpointProperties {
      connectionTimeout = connectionTimeout > 0 ? connectionTimeout : DEFAULT_CONNECT_TIMEOUT_MS;
      readTimeout = readTimeout > 0 ? readTimeout : DEFAULT_READ_TIMEOUT_MS;
    }
  }
}
