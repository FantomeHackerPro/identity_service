package fr.ece.identity_service.configs.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.enums.ServiceAuthMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Implémentation {@code client_credentials} de {@link ServiceTokenService} : obtention du jeton
 * technique auprès de Keycloak, cache mémoire borné (marge de sécurité avant expiration, {@code
 * RG-ID-INC-06-007}) et stratégie fail closed ({@code 503 DEPENDENCY_UNAVAILABLE}).
 *
 * <p>Le jeton brut et le secret client ne sont jamais journalisés ({@code RG-ID-INC-06-008}). Le
 * client technique utilisé ici est distinct du client d'administration Keycloak ({@code
 * ASP-ID-INC-06-002}).
 */
public class ServiceTokenServiceProvider implements ServiceTokenService {

  private static final long EXPIRY_SAFETY_MARGIN_SECONDS = 30L;

  private final RestClient restClient;
  private final AspenIntegrationsProperties.KeycloakProperties keycloakProperties;
  private final AspenIntegrationsProperties.ServiceAuthProperties serviceAuthProperties;
  private final Clock clock;
  private final OutboundCallExecutor outboundCallExecutor;
  private final ReentrantLock tokenLock = new ReentrantLock();

  private volatile CachedToken cachedToken;

  public ServiceTokenServiceProvider(
      RestClient restClient,
      AspenIntegrationsProperties.KeycloakProperties keycloakProperties,
      AspenIntegrationsProperties.ServiceAuthProperties serviceAuthProperties,
      Clock clock,
      OutboundCallExecutor outboundCallExecutor) {
    this.restClient = restClient;
    this.keycloakProperties = keycloakProperties;
    this.serviceAuthProperties = serviceAuthProperties;
    this.clock = clock;
    this.outboundCallExecutor = outboundCallExecutor;
  }

  @Override
  public ServiceAuthMode mode() {
    return serviceAuthProperties.mode();
  }

  @Override
  public Optional<String> technicalAccessToken() {
    if (serviceAuthProperties.mode() != ServiceAuthMode.TECHNICAL) {
      return Optional.empty();
    }
    return Optional.of(getTechnicalAccessToken());
  }

  private String getTechnicalAccessToken() {
    Instant now = Instant.now(clock);
    CachedToken current = cachedToken;
    if (current != null && now.isBefore(current.expiresAt())) {
      return current.token();
    }

    tokenLock.lock();
    try {
      now = Instant.now(clock);
      current = cachedToken;
      if (current != null && now.isBefore(current.expiresAt())) {
        return current.token();
      }

      if (serviceAuthProperties.clientId().isBlank()
          || serviceAuthProperties.clientSecret().isBlank()) {
        // Fail closed : un mode technique sans identité dédiée ne doit jamais émettre d'appel.
        throw new ApiException(
            ErrorCode.DEPENDENCY_UNAVAILABLE, "Technical service client is not configured");
      }

      MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
      form.add("grant_type", "client_credentials");
      form.add("client_id", serviceAuthProperties.clientId());
      form.add("client_secret", serviceAuthProperties.clientSecret());
      if (!serviceAuthProperties.audience().isBlank()) {
        form.add("audience", serviceAuthProperties.audience());
      }
      if (!serviceAuthProperties.scopes().isEmpty()) {
        form.add("scope", String.join(" ", serviceAuthProperties.scopes()));
      }

      TokenResponse tokenResponse =
          outboundCallExecutor.execute(
              "keycloak",
              "service_token",
              () ->
                  restClient
                      .post()
                      .uri(
                          "/realms/{realm}/protocol/openid-connect/token",
                          keycloakProperties.realm())
                      .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                      .body(form)
                      .retrieve()
                      .body(TokenResponse.class),
              OutboundFailurePolicies.standard("Service authentication unavailable"));

      if (tokenResponse == null
          || tokenResponse.accessToken() == null
          || tokenResponse.accessToken().isBlank()) {
        cachedToken = null;
        throw new ApiException(
            ErrorCode.DEPENDENCY_UNAVAILABLE, "Service token endpoint returned an empty token");
      }

      long expiresIn = tokenResponse.expiresIn() > 0 ? tokenResponse.expiresIn() : 60L;
      long effectiveLifetime =
          expiresIn > EXPIRY_SAFETY_MARGIN_SECONDS
              ? expiresIn - EXPIRY_SAFETY_MARGIN_SECONDS
              : Math.max(1L, expiresIn / 2L);
      cachedToken =
          new CachedToken(tokenResponse.accessToken(), now.plusSeconds(effectiveLifetime));
      return cachedToken.token();
    } finally {
      tokenLock.unlock();
    }
  }

  private record CachedToken(String token, Instant expiresAt) {}

  private record TokenResponse(
      @JsonProperty("access_token") String accessToken,
      @JsonProperty("expires_in") long expiresIn) {}
}
