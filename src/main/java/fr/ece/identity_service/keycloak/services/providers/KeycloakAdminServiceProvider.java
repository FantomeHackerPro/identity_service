package fr.ece.identity_service.keycloak.services.providers;

import com.fasterxml.jackson.annotation.JsonProperty;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenIntegrationsProperties;
import fr.ece.identity_service.configs.web.CorrelationIdPropagationInterceptor;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.keycloak.dtos.request.KeycloakCreateUserRequest;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakAdminEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserRepresentation;
import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserSessionRepresentation;
import fr.ece.identity_service.keycloak.services.KeycloakAdminService;
import fr.ece.identity_service.keycloak.services.KeycloakOperationException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Implémentation REST de {@link KeycloakAdminService} avec authentification {@code
 * client_credentials}, cache thread-safe du jeton technique et classification des erreurs.
 */
@Slf4j
@Service
public class KeycloakAdminServiceProvider implements KeycloakAdminService {

  private static final long EXPIRY_SAFETY_MARGIN_SECONDS = 30L;

  private final RestClient restClient;
  private final AspenIntegrationsProperties.KeycloakProperties keycloakProperties;
  private final Clock clock;
  private final MeterRegistry meterRegistry;
  private final ReentrantLock tokenLock = new ReentrantLock();

  private volatile CachedToken cachedToken;

  @Autowired
  public KeycloakAdminServiceProvider(
      AspenIntegrationsProperties integrationsProperties,
      Clock clock,
      MeterRegistry meterRegistry) {
    this(
        RestClientSupport.buildRestClient(
            integrationsProperties.keycloak().baseUrl(),
            integrationsProperties.keycloak().connectionTimeout(),
            integrationsProperties.keycloak().readTimeout(),
            List.of(new CorrelationIdPropagationInterceptor())),
        integrationsProperties.keycloak(),
        clock,
        meterRegistry);
  }

  KeycloakAdminServiceProvider(
      RestClient restClient,
      AspenIntegrationsProperties.KeycloakProperties keycloakProperties,
      Clock clock) {
    this(restClient, keycloakProperties, clock, new SimpleMeterRegistry());
  }

  KeycloakAdminServiceProvider(
      RestClient restClient,
      AspenIntegrationsProperties.KeycloakProperties keycloakProperties,
      Clock clock,
      MeterRegistry meterRegistry) {
    this.restClient = restClient;
    this.keycloakProperties = keycloakProperties;
    this.clock = clock;
    this.meterRegistry = meterRegistry;
  }

  @Override
  public String createUser(KeycloakCreateUserRequest request) {
    Map<String, Object> payload =
        Map.of(
            "username",
            request.username(),
            "email",
            request.email(),
            "firstName",
            request.firstName(),
            "lastName",
            request.lastName(),
            "enabled",
            true,
            "emailVerified",
            false,
            "requiredActions",
            List.of("VERIFY_EMAIL", "UPDATE_PASSWORD"),
            "attributes",
            Map.of("aspenIdentityId", List.of(request.aspenIdentityId().toString())));

    ResponseEntity<Void> response =
        executeWithAdminToken(
            "create_user",
            token ->
                restClient
                    .post()
                    .uri("/admin/realms/{realm}/users", keycloakProperties.realm())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity());

    URI location = response.getHeaders().getLocation();
    if (location != null && location.getPath() != null) {
      String path = location.getPath();
      int lastSlash = path.lastIndexOf('/');
      if (lastSlash >= 0 && lastSlash < path.length() - 1) {
        return path.substring(lastSlash + 1);
      }
    }

    return findByAspenIdentityId(request.aspenIdentityId())
        .map(KeycloakUserRepresentation::id)
        .orElseThrow(
            () ->
                new KeycloakOperationException(
                    true,
                    ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "KEYCLOAK_MISSING_LOCATION",
                    "Keycloak user created without identifiable user id"));
  }

  @Override
  public Optional<KeycloakUserRepresentation> findByAspenIdentityId(UUID aspenIdentityId) {
    String targetId = aspenIdentityId.toString();
    KeycloakUserRepresentation[] users =
        executeWithAdminToken(
            "find_by_aspen_id",
            token ->
                restClient
                    .get()
                    .uri(
                        "/admin/realms/{realm}/users?q=aspenIdentityId:{identityId}&exact=true",
                        keycloakProperties.realm(),
                        targetId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(KeycloakUserRepresentation[].class));
    if (users == null) {
      return Optional.empty();
    }
    return Arrays.stream(users)
        .filter(u -> u.aspenIdentityId().map(targetId::equals).orElse(false))
        .findFirst();
  }

  @Override
  public Optional<KeycloakUserRepresentation> findByEmail(String normalizedEmail) {
    KeycloakUserRepresentation[] users =
        executeWithAdminToken(
            "find_by_email",
            token ->
                restClient
                    .get()
                    .uri(
                        "/admin/realms/{realm}/users?email={email}&exact=true",
                        keycloakProperties.realm(),
                        normalizedEmail)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(KeycloakUserRepresentation[].class));
    if (users == null) {
      return Optional.empty();
    }
    return Arrays.stream(users)
        .filter(u -> u.email() != null && u.email().equalsIgnoreCase(normalizedEmail))
        .findFirst();
  }

  @Override
  public Optional<KeycloakUserRepresentation> findById(String keycloakUserId) {
    try {
      KeycloakUserRepresentation user =
          executeWithAdminToken(
              "find_by_id",
              token ->
                  restClient
                      .get()
                      .uri(
                          "/admin/realms/{realm}/users/{id}",
                          keycloakProperties.realm(),
                          keycloakUserId)
                      .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                      .retrieve()
                      .body(KeycloakUserRepresentation.class));
      return Optional.ofNullable(user);
    } catch (KeycloakOperationException ex) {
      if ("KEYCLOAK_NOT_FOUND".equals(ex.getSafeCode())) {
        return Optional.empty();
      }
      throw ex;
    }
  }

  @Override
  public void sendVerifyEmail(String keycloakUserId) {
    executeWithAdminToken(
        "send_verify_email",
        token ->
            restClient
                .put()
                .uri(
                    "/admin/realms/{realm}/users/{id}/send-verify-email",
                    keycloakProperties.realm(),
                    keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .toBodilessEntity());
  }

  @Override
  public void executeActionsEmail(
      String keycloakUserId, List<String> actions, long lifespanSeconds) {
    executeWithAdminToken(
        "execute_actions_email",
        token ->
            restClient
                .put()
                .uri(
                    "/admin/realms/{realm}/users/{id}/execute-actions-email?lifespan={lifespan}",
                    keycloakProperties.realm(),
                    keycloakUserId,
                    Math.max(0L, lifespanSeconds))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(actions)
                .retrieve()
                .toBodilessEntity());
  }

  @Override
  public void initiateEmailChange(String keycloakUserId, String newEmail) {
    // ASP-ID-INC-13-011 / RG-ID-INC-13-015 : le changement d'email ne doit pas modifier le
    // username (identifiant de login indépendant, INC-07-003..006).
    Map<String, Object> payload =
        Map.of(
            "email", newEmail, "emailVerified", false, "requiredActions", List.of("VERIFY_EMAIL"));

    executeWithAdminToken(
        "initiate_email_change",
        token ->
            restClient
                .put()
                .uri("/admin/realms/{realm}/users/{id}", keycloakProperties.realm(), keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity());

    sendVerifyEmail(keycloakUserId);
  }

  @Override
  public void setUserEnabled(String keycloakUserId, boolean enabled) {
    executeWithAdminToken(
        "set_user_enabled",
        token ->
            restClient
                .put()
                .uri("/admin/realms/{realm}/users/{id}", keycloakProperties.realm(), keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", enabled))
                .retrieve()
                .toBodilessEntity());
  }

  @Override
  public void updateUserProfile(String keycloakUserId, String firstName, String lastName) {
    Map<String, Object> payload = new java.util.LinkedHashMap<>();
    if (firstName != null && !firstName.isBlank()) {
      payload.put("firstName", firstName.strip());
    }
    if (lastName != null && !lastName.isBlank()) {
      payload.put("lastName", lastName.strip());
    }
    if (payload.isEmpty()) {
      return;
    }
    executeWithAdminToken(
        "update_user_profile",
        token ->
            restClient
                .put()
                .uri("/admin/realms/{realm}/users/{id}", keycloakProperties.realm(), keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity());
  }

  @Override
  public void updateUserAccountFields(String keycloakUserId, String username, String email) {
    Map<String, Object> payload = new java.util.LinkedHashMap<>();
    if (username != null && !username.isBlank()) {
      payload.put("username", username.strip());
    }
    if (email != null && !email.isBlank()) {
      payload.put("email", email.strip());
    }
    if (payload.isEmpty()) {
      return;
    }
    executeWithAdminToken(
        "update_user_account_fields",
        token ->
            restClient
                .put()
                .uri("/admin/realms/{realm}/users/{id}", keycloakProperties.realm(), keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity());
  }

  @Override
  public void updateUserAttributes(String keycloakUserId, Map<String, List<String>> attributes) {
    KeycloakUserRepresentation user =
        findById(keycloakUserId)
            .orElseThrow(
                () ->
                    new KeycloakOperationException(
                        false,
                        ErrorCode.IDENTITY_NOT_FOUND,
                        "KEYCLOAK_NOT_FOUND",
                        "Keycloak user not found: " + keycloakUserId));

    Map<String, List<String>> merged =
        user.attributes() != null
            ? new java.util.LinkedHashMap<>(user.attributes())
            : new java.util.LinkedHashMap<>();
    attributes.forEach(
        (key, values) -> {
          if (values == null || values.isEmpty()) {
            merged.remove(key);
          } else {
            merged.put(key, List.copyOf(values));
          }
        });

    executeWithAdminToken(
        "update_user_attributes",
        token ->
            restClient
                .put()
                .uri("/admin/realms/{realm}/users/{id}", keycloakProperties.realm(), keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("attributes", merged))
                .retrieve()
                .toBodilessEntity());
  }

  @Override
  public void revokeSessions(String keycloakUserId) {
    executeWithAdminToken(
        "revoke_sessions",
        token ->
            restClient
                .post()
                .uri(
                    "/admin/realms/{realm}/users/{id}/logout",
                    keycloakProperties.realm(),
                    keycloakUserId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .toBodilessEntity());
  }

  @Override
  public List<KeycloakUserSessionRepresentation> listUserSessions(String keycloakUserId) {
    KeycloakUserSessionRepresentation[] sessions =
        executeWithAdminToken(
            "list_user_sessions",
            token ->
                restClient
                    .get()
                    .uri(
                        "/admin/realms/{realm}/users/{id}/sessions",
                        keycloakProperties.realm(),
                        keycloakUserId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(KeycloakUserSessionRepresentation[].class));
    return sessions == null ? List.of() : Arrays.asList(sessions);
  }

  @Override
  public boolean revokeSession(String keycloakSessionId) {
    try {
      executeWithAdminToken(
          "revoke_session",
          token ->
              restClient
                  .delete()
                  .uri(
                      "/admin/realms/{realm}/sessions/{session}",
                      keycloakProperties.realm(),
                      keycloakSessionId)
                  .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                  .retrieve()
                  .toBodilessEntity());
      return true;
    } catch (KeycloakOperationException ex) {
      if ("KEYCLOAK_NOT_FOUND".equals(ex.getSafeCode())) {
        return false;
      }
      throw ex;
    }
  }

  @Override
  public List<KeycloakUserEventRepresentation> listUserEvents(
      LocalDate dateFrom, LocalDate dateTo, int first, int max) {
    int safeFirst = Math.max(0, first);
    int safeMax = max <= 0 ? 100 : Math.min(max, 500);
    KeycloakUserEventRepresentation[] events =
        executeWithAdminToken(
            "list_user_events",
            token ->
                restClient
                    .get()
                    .uri(
                        uriBuilder -> {
                          var builder =
                              uriBuilder
                                  .path("/admin/realms/{realm}/events")
                                  .queryParam("first", safeFirst)
                                  .queryParam("max", safeMax);
                          if (dateFrom != null) {
                            builder.queryParam("dateFrom", dateFrom.toString());
                          }
                          if (dateTo != null) {
                            builder.queryParam("dateTo", dateTo.toString());
                          }
                          return builder.build(keycloakProperties.realm());
                        })
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(KeycloakUserEventRepresentation[].class));
    return events == null ? List.of() : Arrays.asList(events);
  }

  @Override
  public List<KeycloakAdminEventRepresentation> listAdminEvents(
      LocalDate dateFrom, LocalDate dateTo, int first, int max) {
    int safeFirst = Math.max(0, first);
    int safeMax = max <= 0 ? 100 : Math.min(max, 500);
    KeycloakAdminEventRepresentation[] events =
        executeWithAdminToken(
            "list_admin_events",
            token ->
                restClient
                    .get()
                    .uri(
                        uriBuilder -> {
                          var builder =
                              uriBuilder
                                  .path("/admin/realms/{realm}/admin-events")
                                  .queryParam("first", safeFirst)
                                  .queryParam("max", safeMax);
                          if (dateFrom != null) {
                            builder.queryParam("dateFrom", dateFrom.toString());
                          }
                          if (dateTo != null) {
                            builder.queryParam("dateTo", dateTo.toString());
                          }
                          return builder.build(keycloakProperties.realm());
                        })
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(KeycloakAdminEventRepresentation[].class));
    return events == null ? List.of() : Arrays.asList(events);
  }

  @Override
  public long countRealmUsers() {
    Long count =
        executeWithAdminToken(
            "count_realm_users",
            token ->
                restClient
                    .get()
                    .uri("/admin/realms/{realm}/users/count", keycloakProperties.realm())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(Long.class));
    return count == null ? 0L : count;
  }

  private <T> T executeWithAdminToken(String operation, Function<String, T> call) {
    return recordTimedCall(
        operation,
        () -> {
          String token = getAdminAccessToken(false);
          try {
            return call.apply(token);
          } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.UNAUTHORIZED.value()) {
              log.debug("Keycloak admin token rejected with 401; refreshing token once");
              String refreshedToken = getAdminAccessToken(true);
              try {
                return call.apply(refreshedToken);
              } catch (RestClientResponseException retryEx) {
                throw mapHttpException(retryEx);
              } catch (ResourceAccessException retryEx) {
                throw mapNetworkException(retryEx);
              }
            }
            throw mapHttpException(ex);
          } catch (ResourceAccessException ex) {
            throw mapNetworkException(ex);
          }
        });
  }

  private <T> T recordTimedCall(String operation, Supplier<T> supplier) {
    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "success";
    try {
      return supplier.get();
    } catch (RuntimeException ex) {
      outcome = "failure";
      throw ex;
    } finally {
      sample.stop(
          meterRegistry.timer("aspen.keycloak.calls", "operation", operation, "outcome", outcome));
    }
  }

  private String getAdminAccessToken(boolean forceRefresh) {
    Instant now = Instant.now(clock);
    CachedToken current = cachedToken;
    if (!forceRefresh && current != null && now.isBefore(current.expiresAt())) {
      return current.token();
    }

    tokenLock.lock();
    try {
      now = Instant.now(clock);
      current = cachedToken;
      if (!forceRefresh && current != null && now.isBefore(current.expiresAt())) {
        return current.token();
      }
      if (forceRefresh) {
        cachedToken = null;
      }

      MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
      form.add("grant_type", "client_credentials");
      form.add("client_id", keycloakProperties.admin().clientId());
      form.add("client_secret", keycloakProperties.admin().clientSecret());

      TokenResponse tokenResponse;
      try {
        tokenResponse =
            restClient
                .post()
                .uri("/realms/{realm}/protocol/openid-connect/token", keycloakProperties.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);
      } catch (RestClientResponseException ex) {
        throw mapHttpException(ex);
      } catch (ResourceAccessException ex) {
        throw mapNetworkException(ex);
      }

      if (tokenResponse == null
          || tokenResponse.accessToken() == null
          || tokenResponse.accessToken().isBlank()) {
        throw new KeycloakOperationException(
            true,
            ErrorCode.DEPENDENCY_UNAVAILABLE,
            "KEYCLOAK_TOKEN_EMPTY",
            "Keycloak token endpoint returned empty access token");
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

  private KeycloakOperationException mapHttpException(RestClientResponseException ex) {
    int status = ex.getStatusCode().value();
    if (status == HttpStatus.CONFLICT.value()) {
      return new KeycloakOperationException(
          false,
          ErrorCode.EMAIL_ALREADY_EXISTS,
          "KEYCLOAK_CONFLICT",
          "User already exists in Keycloak",
          ex);
    }
    if (status == HttpStatus.NOT_FOUND.value()) {
      return new KeycloakOperationException(
          false,
          ErrorCode.IDENTITY_NOT_FOUND,
          "KEYCLOAK_NOT_FOUND",
          "Keycloak resource not found",
          ex);
    }
    boolean transientError = status == 429 || status >= 500;
    return new KeycloakOperationException(
        transientError,
        ErrorCode.DEPENDENCY_UNAVAILABLE,
        "KEYCLOAK_HTTP_" + status,
        "Keycloak request failed with status " + status,
        ex);
  }

  private KeycloakOperationException mapNetworkException(ResourceAccessException ex) {
    return new KeycloakOperationException(
        true,
        ErrorCode.DEPENDENCY_UNAVAILABLE,
        "KEYCLOAK_UNREACHABLE",
        "Keycloak unreachable: " + ex.getClass().getSimpleName(),
        ex);
  }

  private record CachedToken(String token, Instant expiresAt) {}

  private record TokenResponse(
      @JsonProperty("access_token") String accessToken,
      @JsonProperty("expires_in") long expiresIn) {}
}
