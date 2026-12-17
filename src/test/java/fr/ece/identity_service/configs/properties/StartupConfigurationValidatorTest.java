package fr.ece.identity_service.configs.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class StartupConfigurationValidatorTest {

  @Test
  void shouldFailWhenNoActiveProfileIsConfigured() {
    MockEnvironment env = baseEnvironment();
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            localSecurityProperties(List.of("http://localhost:3000")),
            localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("explicit Spring profile");
  }

  @Test
  void shouldFailWhenCriticalParameterIsMissing() {
    MockEnvironment env =
        new MockEnvironment()
            .withProperty(
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                "http://localhost:8081/certs");
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            localSecurityProperties(List.of("http://localhost:3000")),
            localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("issuer-uri");
  }

  @Test
  void shouldSucceedWithValidLocalConfiguration() {
    MockEnvironment env = baseEnvironment();
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            localSecurityProperties(List.of("http://localhost:3000", "http://localhost:5173")),
            localIntegrationsProperties());

    assertThatCode(validator::validate).doesNotThrowAnyException();
  }

  @Test
  void shouldRejectWildcardCorsOrigin() {
    MockEnvironment env = baseEnvironment();
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env, localSecurityProperties(List.of("*")), localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("wildcard '*'");
  }

  @Test
  void shouldRejectInsecureProdConfigurationWithHttpOrSwaggerOrPlaceholderSecret() {
    MockEnvironment env = baseEnvironment();
    env.setActiveProfiles("prod");
    env.setProperty("spring.datasource.username", "aspen_prod");
    env.setProperty("spring.datasource.password", "change-me-local-only");

    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            new SecurityProperties(
                true,
                new SecurityProperties.JwtProperties(
                    "aspen-identity-api", Duration.ofSeconds(2), Duration.ofSeconds(5), List.of()),
                new SecurityProperties.CorsProperties(List.of("https://app.aspen.example")),
                new SecurityProperties.InternalProperties(
                    List.of("aspen-security-service"), List.of())),
            localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("swagger-public must be false")
        .hasMessageContaining("must not use a placeholder value")
        .hasMessageContaining("must use HTTPS");
  }

  @Test
  void shouldApplyStrictChecksToStagingProfile() {
    // ASP-ID-INC-20-002 : staging = même durcissement que prod (HTTPS, secrets, swagger off).
    MockEnvironment env = baseEnvironment();
    env.setActiveProfiles("staging");
    env.setProperty("spring.datasource.username", "aspen_staging");
    env.setProperty("spring.datasource.password", "change-me-local-only");

    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            new SecurityProperties(
                true,
                new SecurityProperties.JwtProperties(
                    "aspen-identity-api", Duration.ofSeconds(2), Duration.ofSeconds(5), List.of()),
                new SecurityProperties.CorsProperties(List.of("https://app.aspen.example")),
                new SecurityProperties.InternalProperties(
                    List.of("aspen-security-service"), List.of())),
            localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("swagger-public must be false")
        .hasMessageContaining("must not use a placeholder value")
        .hasMessageContaining("must use HTTPS");
  }

  @Test
  void shouldSucceedWithHardenedProdConfiguration() {
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles("prod");
    env.setProperty(
        "spring.security.oauth2.resourceserver.jwt.issuer-uri",
        "https://sso.aspen.example/realms/aspen");
    env.setProperty(
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
        "https://sso.aspen.example/realms/aspen/protocol/openid-connect/certs");
    env.setProperty("spring.datasource.username", "aspen_prod");
    env.setProperty("spring.datasource.password", "ultra-strong-runtime-secret");

    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            new SecurityProperties(
                false,
                new SecurityProperties.JwtProperties(
                    "aspen-identity-api", Duration.ofSeconds(2), Duration.ofSeconds(5), List.of()),
                new SecurityProperties.CorsProperties(List.of("https://app.aspen.example")),
                new SecurityProperties.InternalProperties(
                    List.of("aspen-security-service"), List.of())),
            new AspenIntegrationsProperties(
                new AspenIntegrationsProperties.KeycloakProperties(
                    "https://sso.aspen.example",
                    "aspen",
                    new AspenIntegrationsProperties.AdminProperties(
                        "aspen-identity-admin", "runtime-admin-secret"),
                    3000,
                    5000),
                new AspenIntegrationsProperties.ServiceEndpointProperties(
                    "https://security.aspen.example", 3000, 5000),
                new AspenIntegrationsProperties.ServiceEndpointProperties(
                    "https://pm.aspen.example", 3000, 5000),
                new AspenIntegrationsProperties.NotificationServiceProperties(
                    "https://notify.aspen.example", 3000, 5000, false),
                new AspenIntegrationsProperties.ServiceEndpointProperties(
                    "https://storage.aspen.example", 3000, 5000),
                new AspenIntegrationsProperties.ServiceAuthProperties(
                    null, "", "", "", List.of())));

    assertThatCode(validator::validate).doesNotThrowAnyException();
  }

  @Test
  void shouldRejectRealmDifferentFromVersionedReferential() {
    MockEnvironment env = baseEnvironment();
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            localSecurityProperties(List.of("http://localhost:3000")),
            integrationsWith(
                new AspenIntegrationsProperties.KeycloakProperties(
                    "http://localhost:8081",
                    "other-realm",
                    new AspenIntegrationsProperties.AdminProperties("aspen-identity-admin", ""),
                    3000,
                    5000),
                new AspenIntegrationsProperties.ServiceAuthProperties(
                    null, "", "", "", List.of())));

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("realm referential");
  }

  @Test
  void shouldRejectIssuerUriTargetingAnotherRealm() {
    MockEnvironment env =
        new MockEnvironment()
            .withProperty(
                "spring.security.oauth2.resourceserver.jwt.issuer-uri",
                "http://localhost:8081/realms/other")
            .withProperty(
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                "http://localhost:8081/realms/other/protocol/openid-connect/certs");
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            localSecurityProperties(List.of("http://localhost:3000")),
            localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("issuer-uri must target the realm path /realms/aspen");
  }

  @Test
  void shouldRejectJwksUriOutsideRealmCertsPath() {
    MockEnvironment env =
        new MockEnvironment()
            .withProperty(
                "spring.security.oauth2.resourceserver.jwt.issuer-uri",
                "http://localhost:8081/realms/aspen")
            .withProperty(
                "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                "http://localhost:8081/realms/aspen/certs");
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            localSecurityProperties(List.of("http://localhost:3000")),
            localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("jwk-set-uri must point to");
  }

  @Test
  void shouldRejectIdenticalAdminAndServiceAuthClients() {
    MockEnvironment env = baseEnvironment();
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            localSecurityProperties(List.of("http://localhost:3000")),
            integrationsWith(
                localIntegrationsProperties().keycloak(),
                new AspenIntegrationsProperties.ServiceAuthProperties(
                    null, "aspen-identity-admin", "", "", List.of())));

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("must be distinct clients");
  }

  @Test
  void shouldRejectIdentityOwnedClientOnInternalAllowlist() {
    MockEnvironment env = baseEnvironment();
    env.setActiveProfiles("local");
    StartupConfigurationValidator validator =
        new StartupConfigurationValidator(
            env,
            new SecurityProperties(
                true,
                new SecurityProperties.JwtProperties(
                    "aspen-identity-api", Duration.ofSeconds(2), Duration.ofSeconds(5), List.of()),
                new SecurityProperties.CorsProperties(List.of("http://localhost:3000")),
                new SecurityProperties.InternalProperties(
                    List.of("aspen-identity-admin"), List.of())),
            localIntegrationsProperties());

    assertThatThrownBy(validator::validate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("must not be allowed on /api/v1/internal/** endpoints");
  }

  @Test
  void applicationYamlShouldNotDeclareImplicitActiveProfileOrHardcodedSecrets() {
    YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new ClassPathResource("application.yaml"));
    Properties props = yaml.getObject();

    assertThat(props).isNotNull();
    assertThat(props.getProperty("spring.profiles.active")).isNull();
    assertThat(props.getProperty("spring.datasource.password")).isEqualTo("${DB_PASSWORD:}");
    assertThat(props.getProperty("aspen.integrations.keycloak.admin.client-secret"))
        .isEqualTo("${KEYCLOAK_ADMIN_CLIENT_SECRET:}");
    assertThat(props.getProperty("server.port")).contains("SERVER_PORT");
    assertThat(props.getProperty("aspen.integrations.keycloak.base-url")).contains("8080");
  }

  private static MockEnvironment baseEnvironment() {
    return new MockEnvironment()
        .withProperty(
            "spring.security.oauth2.resourceserver.jwt.issuer-uri",
            "http://localhost:8081/realms/aspen")
        .withProperty(
            "spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
            "http://localhost:8081/realms/aspen/protocol/openid-connect/certs");
  }

  private static SecurityProperties localSecurityProperties(List<String> origins) {
    return new SecurityProperties(
        true,
        new SecurityProperties.JwtProperties(
            "aspen-identity-api", Duration.ofSeconds(2), Duration.ofSeconds(5), List.of()),
        new SecurityProperties.CorsProperties(origins),
        new SecurityProperties.InternalProperties(List.of("aspen-security-service"), List.of()));
  }

  private static AspenIntegrationsProperties integrationsWith(
      AspenIntegrationsProperties.KeycloakProperties keycloak,
      AspenIntegrationsProperties.ServiceAuthProperties serviceAuth) {
    AspenIntegrationsProperties base = localIntegrationsProperties();
    return new AspenIntegrationsProperties(
        keycloak,
        base.securityService(),
        base.projectManagementService(),
        base.notificationService(),
        base.objectStorage(),
        serviceAuth);
  }

  private static AspenIntegrationsProperties localIntegrationsProperties() {
    return new AspenIntegrationsProperties(
        new AspenIntegrationsProperties.KeycloakProperties(
            "http://localhost:8081",
            "aspen",
            new AspenIntegrationsProperties.AdminProperties("aspen-identity-admin", ""),
            3000,
            5000),
        new AspenIntegrationsProperties.ServiceEndpointProperties(
            "http://localhost:8082", 3000, 5000),
        new AspenIntegrationsProperties.ServiceEndpointProperties(
            "http://localhost:8083", 3000, 5000),
        new AspenIntegrationsProperties.NotificationServiceProperties(
            "http://localhost:8084", 3000, 5000, false),
        new AspenIntegrationsProperties.ServiceEndpointProperties(
            "http://localhost:8085", 3000, 5000),
        new AspenIntegrationsProperties.ServiceAuthProperties(null, "", "", "", List.of()));
  }
}
