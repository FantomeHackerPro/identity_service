package fr.ece.identity_service.configs.properties;

import fr.ece.identity_service.configs.security.KeycloakGovernanceReferential;
import fr.ece.identity_service.enums.ServiceAuthMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Validateur de démarrage garantissant la sélection explicite d'un profil Spring, la présence des
 * paramètres critiques et le durcissement TLS/secrets hors environnements {@code local}/{@code
 * test} ({@code ASP-ID-INC-01-001..005}, {@code RG-ID-INC-01-001..009}).
 */
@Component
@RequiredArgsConstructor
public class StartupConfigurationValidator implements InitializingBean {

  private static final Set<String> PLACEHOLDER_VALUES =
      Set.of("change-me-local-only", "changeme", "change-me", "secret", "test-admin-secret");

  private final Environment environment;
  private final SecurityProperties securityProperties;
  private final AspenIntegrationsProperties integrationsProperties;

  @Override
  public void afterPropertiesSet() {
    validate();
  }

  public void validate() {
    String[] activeProfiles = environment.getActiveProfiles();
    if (activeProfiles.length == 0) {
      throw new IllegalStateException(
          "An explicit Spring profile (local, test, staging, prod) must be configured via"
              + " SPRING_PROFILES_ACTIVE or spring.profiles.active");
    }

    List<String> errors = new ArrayList<>();
    boolean strictProd = environment.matchesProfiles("prod", "staging");

    requireNonBlank(
        errors,
        "spring.security.oauth2.resourceserver.jwt.issuer-uri",
        environment.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri"));
    requireNonBlank(
        errors,
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        environment.getProperty("spring.security.oauth2.resourceserver.jwt.jwk-set-uri"));
    requireNonBlank(errors, "aspen.security.jwt.audience", securityProperties.jwt().audience());
    requireNonBlank(
        errors,
        "aspen.integrations.keycloak.base-url",
        integrationsProperties.keycloak().baseUrl());
    requireNonBlank(
        errors, "aspen.integrations.keycloak.realm", integrationsProperties.keycloak().realm());
    requireNonBlank(
        errors,
        "aspen.integrations.security-service.base-url",
        integrationsProperties.securityService().baseUrl());
    requireNonBlank(
        errors,
        "aspen.integrations.project-management-service.base-url",
        integrationsProperties.projectManagementService().baseUrl());

    validateCorsOrigins(errors, strictProd);
    validateServiceAuth(errors, strictProd);
    validateKeycloakGovernance(errors);

    if (strictProd) {
      validateStrictEnvironment(errors);
    }

    if (!errors.isEmpty()) {
      throw new IllegalStateException(
          "Invalid startup configuration: " + String.join("; ", errors));
    }
  }

  /**
   * Garantit qu'un mode technique interservices ({@code TECHNICAL}) dispose toujours d'une identité
   * dédiée ({@code ASP-ID-INC-06-001/06-002}, fail closed).
   */
  private void validateServiceAuth(List<String> errors, boolean strictProd) {
    AspenIntegrationsProperties.ServiceAuthProperties serviceAuth =
        integrationsProperties.serviceAuth();
    if (serviceAuth.mode() != ServiceAuthMode.TECHNICAL) {
      return;
    }
    requireNonBlank(errors, "aspen.integrations.service-auth.client-id", serviceAuth.clientId());
    requireNonBlank(
        errors, "aspen.integrations.service-auth.client-secret", serviceAuth.clientSecret());
    if (strictProd) {
      rejectPlaceholder(
          errors, "aspen.integrations.service-auth.client-secret", serviceAuth.clientSecret());
    }
  }

  /**
   * Contrôles de gouvernance Keycloak ({@code ASP-ID-INC-01-006..012}, {@code
   * RG-ID-INC-01-007..010}) : realm de référence, cohérence des URI issuer/JWKS et moindre
   * privilège des clients techniques (détection d'écarts avec le référentiel versionné).
   */
  private void validateKeycloakGovernance(List<String> errors) {
    String realm = integrationsProperties.keycloak().realm();
    String effectiveRealm =
        (realm == null || realm.isBlank()) ? KeycloakGovernanceReferential.REALM : realm.strip();
    if (!KeycloakGovernanceReferential.REALM.equals(effectiveRealm)) {
      errors.add(
          "aspen.integrations.keycloak.realm must be '"
              + KeycloakGovernanceReferential.REALM
              + "' per the versioned realm referential ("
              + KeycloakGovernanceReferential.REFERENTIAL_VERSION
              + ")");
    }

    String issuerUri =
        environment.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri");
    String jwkSetUri =
        environment.getProperty("spring.security.oauth2.resourceserver.jwt.jwk-set-uri");
    String realmPath = "/realms/" + effectiveRealm;
    if (issuerUri != null && !issuerUri.strip().endsWith(realmPath)) {
      errors.add(
          "spring.security.oauth2.resourceserver.jwt.issuer-uri must target the realm path "
              + realmPath);
    }
    String jwksSuffix = realmPath + "/protocol/openid-connect/certs";
    if (jwkSetUri != null && !jwkSetUri.strip().contains(jwksSuffix)) {
      errors.add(
          "spring.security.oauth2.resourceserver.jwt.jwk-set-uri must point to " + jwksSuffix);
    }

    String adminClientId = integrationsProperties.keycloak().admin().clientId();
    String serviceAuthClientId = integrationsProperties.serviceAuth().clientId();
    if (isNonBlank(adminClientId)
        && isNonBlank(serviceAuthClientId)
        && adminClientId.strip().equals(serviceAuthClientId.strip())) {
      errors.add("Keycloak admin client and service-auth client must be distinct clients");
    }
    List<String> internalAllowed = securityProperties.internal().allowedClientIds();
    for (String identityOwnedClient : List.of(adminClientId, serviceAuthClientId)) {
      if (isNonBlank(identityOwnedClient)
          && internalAllowed.contains(identityOwnedClient.strip())) {
        errors.add(
            "Identity-owned Keycloak client '"
                + identityOwnedClient.strip()
                + "' must not be allowed on /api/v1/internal/** endpoints");
      }
    }
  }

  private static boolean isNonBlank(String value) {
    return value != null && !value.isBlank();
  }

  private void validateCorsOrigins(List<String> errors, boolean strictProd) {
    List<String> origins = securityProperties.cors().allowedOrigins();
    for (String origin : origins) {
      if ("*".equals(origin.trim())) {
        errors.add("aspen.security.cors.allowed-origins must not contain wildcard '*'");
      }
    }
    if (strictProd && origins.isEmpty()) {
      errors.add("aspen.security.cors.allowed-origins must be configured in prod/staging");
    }
  }

  private void validateStrictEnvironment(List<String> errors) {
    if (securityProperties.swaggerPublic()) {
      errors.add("aspen.security.swagger-public must be false in prod/staging");
    }
    requireNonBlank(
        errors,
        "spring.datasource.username",
        environment.getProperty("spring.datasource.username"));
    requireNonBlank(
        errors,
        "spring.datasource.password",
        environment.getProperty("spring.datasource.password"));
    requireNonBlank(
        errors,
        "aspen.integrations.keycloak.admin.client-id",
        integrationsProperties.keycloak().admin().clientId());
    requireNonBlank(
        errors,
        "aspen.integrations.keycloak.admin.client-secret",
        integrationsProperties.keycloak().admin().clientSecret());

    rejectPlaceholder(
        errors,
        "spring.datasource.password",
        environment.getProperty("spring.datasource.password"));
    rejectPlaceholder(
        errors,
        "aspen.integrations.keycloak.admin.client-secret",
        integrationsProperties.keycloak().admin().clientSecret());

    requireHttps(
        errors,
        "spring.security.oauth2.resourceserver.jwt.issuer-uri",
        environment.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri"));
    requireHttps(
        errors,
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        environment.getProperty("spring.security.oauth2.resourceserver.jwt.jwk-set-uri"));
    requireHttps(
        errors,
        "aspen.integrations.keycloak.base-url",
        integrationsProperties.keycloak().baseUrl());
    requireHttps(
        errors,
        "aspen.integrations.security-service.base-url",
        integrationsProperties.securityService().baseUrl());
    requireHttps(
        errors,
        "aspen.integrations.project-management-service.base-url",
        integrationsProperties.projectManagementService().baseUrl());
    requireHttps(
        errors,
        "aspen.integrations.notification-service.base-url",
        integrationsProperties.notificationService().baseUrl());
    requireHttps(
        errors,
        "aspen.integrations.object-storage.base-url",
        integrationsProperties.objectStorage().baseUrl());
  }

  private static void requireNonBlank(List<String> errors, String key, String value) {
    if (value == null || value.isBlank()) {
      errors.add(key + " must be configured");
    }
  }

  private static void rejectPlaceholder(List<String> errors, String key, String value) {
    if (value != null && PLACEHOLDER_VALUES.contains(value.strip().toLowerCase(Locale.ROOT))) {
      errors.add(key + " must not use a placeholder value in prod/staging");
    }
  }

  private static void requireHttps(List<String> errors, String key, String rawUrl) {
    if (rawUrl == null || rawUrl.isBlank()) {
      return;
    }
    try {
      URI uri = URI.create(rawUrl.strip());
      if (!"https".equalsIgnoreCase(uri.getScheme())) {
        errors.add(key + " must use HTTPS in prod/staging");
      }
    } catch (IllegalArgumentException ex) {
      errors.add(key + " is not a valid URI");
    }
  }
}
