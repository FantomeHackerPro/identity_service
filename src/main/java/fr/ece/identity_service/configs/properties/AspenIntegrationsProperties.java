package fr.ece.identity_service.configs.properties;

import fr.ece.identity_service.enums.ServiceAuthMode;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés externalisées des intégrations REST (Keycloak, Security Service, PM Service,
 * Notification Service, Object Storage) et de l'authentification sortante interservices.
 */
@ConfigurationProperties(prefix = "aspen.integrations")
public record AspenIntegrationsProperties(
    KeycloakProperties keycloak,
    ServiceEndpointProperties securityService,
    ServiceEndpointProperties projectManagementService,
    NotificationServiceProperties notificationService,
    ServiceEndpointProperties objectStorage,
    ServiceAuthProperties serviceAuth) {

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
    notificationService =
        notificationService != null
            ? notificationService
            : new NotificationServiceProperties(
                "http://localhost:8084",
                DEFAULT_CONNECT_TIMEOUT_MS,
                DEFAULT_READ_TIMEOUT_MS,
                false);
    objectStorage =
        objectStorage != null
            ? objectStorage
            : new ServiceEndpointProperties(
                "http://localhost:8085", DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS);
    serviceAuth =
        serviceAuth != null ? serviceAuth : new ServiceAuthProperties(null, "", "", "", null);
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

  public record NotificationServiceProperties(
      String baseUrl, int connectionTimeout, int readTimeout, boolean syncEnabled) {
    public NotificationServiceProperties {
      connectionTimeout = connectionTimeout > 0 ? connectionTimeout : DEFAULT_CONNECT_TIMEOUT_MS;
      readTimeout = readTimeout > 0 ? readTimeout : DEFAULT_READ_TIMEOUT_MS;
    }
  }

  /**
   * Authentification des appels sortants interservices, distincte du client d'administration
   * Keycloak ({@code ASP-ID-INC-06-001..003}).
   *
   * @param mode stratégie par défaut des clients REST sortants ; {@code USER_BEARER} lorsque absent
   * @param clientId identifiant du client technique dédié ({@code TECHNICAL} uniquement)
   * @param clientSecret secret du client technique dédié (jamais journalisé, hors Git)
   * @param audience audience du destinataire demandée au jeton technique ({@code RG-ID-INC-06-003})
   * @param scopes scopes demandés au jeton technique (moindre privilège, {@code RG-ID-INC-06-004})
   */
  public record ServiceAuthProperties(
      ServiceAuthMode mode,
      String clientId,
      String clientSecret,
      String audience,
      List<String> scopes) {

    public ServiceAuthProperties {
      mode = mode != null ? mode : ServiceAuthMode.USER_BEARER;
      clientId = clientId != null ? clientId.trim() : "";
      clientSecret = clientSecret != null ? clientSecret : "";
      audience = audience != null ? audience.trim() : "";
      scopes =
          scopes != null
              ? scopes.stream()
                  .filter(scope -> scope != null && !scope.isBlank())
                  .map(String::trim)
                  .toList()
              : List.of();
    }
  }
}
