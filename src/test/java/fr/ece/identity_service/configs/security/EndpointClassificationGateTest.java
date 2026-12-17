package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.security.EndpointSecurityCatalog.EndpointEntry;
import fr.ece.identity_service.integration.security.PermissionCode;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * Quality Gate automatisé garantissant qu'aucun endpoint REST n'est introduit sans classification
 * explicite, autorisation associée et cohérence avec {@link SelfServiceEndpoints} et {@link
 * PermissionCode} ({@code ASP-ID-INC-05-001..010}, {@code CA-ID-INC-05-009}).
 */
class EndpointClassificationGateTest {

  /** Référence SpEL obligatoire vers le bean de décision central ({@code ASP-ID-INC-04-001}). */
  private static final String CENTRAL_DECISION_BEAN_CALL = "securityDecisionService.hasPermission(";

  private record DiscoveredEndpoint(
      HttpMethod method, String path, Class<?> controllerClass, Method handlerMethod) {}

  @Test
  void allDiscoveredRestEndpointsMustBeExplicitlyClassifiedAndProtected() throws Exception {
    List<DiscoveredEndpoint> discovered = discoverAllRestEndpoints();
    assertThat(discovered).hasSize(92);

    Set<String> catalogKeys = new HashSet<>();
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      String key = entry.method().name() + " " + entry.pathPattern();
      assertThat(catalogKeys.add(key))
          .as("Duplicate entry in EndpointSecurityCatalog: %s", key)
          .isTrue();
    }

    Set<String> discoveredKeys = new HashSet<>();
    Map<String, String> permissionConstantNamesByValue = collectPermissionConstantNamesByValue();

    for (DiscoveredEndpoint endpoint : discovered) {
      String key = endpoint.method().name() + " " + endpoint.path();
      discoveredKeys.add(key);

      EndpointEntry entry =
          EndpointSecurityCatalog.findRestEndpoint(endpoint.method(), endpoint.path())
              .orElseThrow(
                  () ->
                      new AssertionError(
                          "Unclassified REST endpoint detected (CA-ID-INC-05-009): "
                              + key
                              + " in "
                              + endpoint.controllerClass().getSimpleName()));

      PreAuthorize preAuthorize =
          AnnotatedElementUtils.findMergedAnnotation(endpoint.handlerMethod(), PreAuthorize.class);

      switch (entry.classification()) {
        case PROTECTED_PERMISSION -> {
          assertThat(preAuthorize)
              .as("PROTECTED_PERMISSION endpoint must declare @PreAuthorize: %s", key)
              .isNotNull();
          assertThat(permissionConstantNamesByValue.keySet())
              .as("PermissionCode must define %s for %s", entry.requiredPolicyOrPermission(), key)
              .contains(entry.requiredPolicyOrPermission());
          assertThat(preAuthorize.value())
              .as("@PreAuthorize on %s must reference %s", key, entry.requiredPolicyOrPermission())
              .contains(
                  "PermissionCode)."
                      + permissionConstantNamesByValue.get(entry.requiredPolicyOrPermission()));
          assertThat(preAuthorize.value())
              .as(
                  "PROTECTED_PERMISSION endpoint must be evaluated centrally via"
                      + " SecurityDecisionService (ASP-ID-INC-04-001): %s",
                  key)
              .contains(CENTRAL_DECISION_BEAN_CALL);
        }
        case SELF_SERVICE_EXEMPTED -> {
          assertThat(preAuthorize)
              .as("SELF_SERVICE_EXEMPTED endpoint must not invoke Security Service: %s", key)
              .isNull();
          assertThat(SelfServiceEndpoints.isExempted(endpoint.path()))
              .as("SELF_SERVICE_EXEMPTED endpoint must be listed in SelfServiceEndpoints: %s", key)
              .isTrue();
        }
        case INTERNAL_SERVICE -> {
          assertThat(endpoint.path())
              .as("INTERNAL_SERVICE endpoint must live under /api/v1/internal/: %s", key)
              .startsWith("/api/v1/internal/");
          assertThat(preAuthorize).isNull();
        }
        case PUBLIC, INFRASTRUCTURE_AUTHENTICATED ->
            throw new AssertionError("Business REST endpoint must not be PUBLIC/INFRA: " + key);
      }
    }

    assertThat(catalogKeys)
        .as("EndpointSecurityCatalog must match discovered REST endpoints 1-to-1")
        .containsExactlyInAnyOrderElementsOf(discoveredKeys);

    Set<String> catalogSelfServicePaths = new HashSet<>();
    EndpointSecurityCatalog.REST_ENDPOINTS.stream()
        .filter(e -> e.classification() == EndpointSecurityClassification.SELF_SERVICE_EXEMPTED)
        .map(EndpointEntry::pathPattern)
        .forEach(catalogSelfServicePaths::add);
    assertThat(SelfServiceEndpoints.EXEMPTED_PATH_PATTERNS)
        .containsExactlyInAnyOrderElementsOf(catalogSelfServicePaths);
  }

  @Test
  void selfServiceExemptionsMustBeExactMatchAndNeverCoverProtectedPaths() {
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      if (entry.classification() == EndpointSecurityClassification.PROTECTED_PERMISSION) {
        assertThat(SelfServiceEndpoints.isExempted(entry.pathPattern()))
            .as("Protected endpoint must never be self-service exempted: %s", entry.pathPattern())
            .isFalse();
      }
    }

    assertThat(SelfServiceEndpoints.isExempted("/api/v1/identities/me")).isTrue();
    assertThat(SelfServiceEndpoints.isExempted("/api/v1/identities/me/hidden")).isFalse();
    assertThat(SelfServiceEndpoints.isExempted("/api/v1/identities/me/contacts/extra")).isFalse();
    assertThat(SelfServiceEndpoints.isExempted("/api/v1/identities/{id}")).isFalse();
    assertThat(SelfServiceEndpoints.isExempted("/api/v1/preferences/users/{userId}")).isFalse();
    assertThat(SelfServiceEndpoints.isExempted("/api/v1/directory/users")).isFalse();
  }

  @Test
  void exemptionsMustBeIndividuallyRegisteredJustifiedAndConsistentWithCatalog() {
    Map<String, EndpointEntry> exemptedEndpoints = new HashMap<>();
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      if (entry.classification() != EndpointSecurityClassification.PROTECTED_PERMISSION) {
        exemptedEndpoints.put(entry.method().name() + " " + entry.pathPattern(), entry);
      }
    }
    for (EndpointEntry entry : EndpointSecurityCatalog.INFRASTRUCTURE_ENDPOINTS) {
      exemptedEndpoints.put(entry.method().name() + " " + entry.pathPattern(), entry);
    }

    Set<String> registryKeys = new HashSet<>();
    for (EndpointExemptions.ExemptionEntry exemption : EndpointExemptions.EXEMPTIONS) {
      String key = exemption.method().name() + " " + exemption.pathPattern();
      assertThat(registryKeys.add(key))
          .as("Duplicate exemption in EndpointExemptions: %s", key)
          .isTrue();
      assertThat(exemption.justification())
          .as("Exemption must be justified (RG-ID-INC-05-007): %s", key)
          .isNotBlank();
      assertThat(exemption.localControls())
          .as("Exemption must document its local controls (RG-ID-INC-05-006): %s", key)
          .isNotBlank();

      EndpointEntry catalogEntry = exemptedEndpoints.get(key);
      assertThat(catalogEntry).as("Exemption without matching catalog entry: %s", key).isNotNull();
      assertThat(exemption.classification())
          .as("Exemption classification must match catalog: %s", key)
          .isEqualTo(catalogEntry.classification());

      boolean businessExemption =
          exemption.classification() == EndpointSecurityClassification.SELF_SERVICE_EXEMPTED
              || exemption.classification() == EndpointSecurityClassification.INTERNAL_SERVICE;
      if (businessExemption) {
        assertThat(exemption.pathPattern())
            .as(
                "Business exemption must be an exact path, never a generic prefix"
                    + " (RG-ID-INC-05-004): %s",
                key)
            .doesNotContain("*");
      }
      if (exemption.pathPattern().contains("*")) {
        assertThat(exemption.classification())
            .as("Wildcard exemption only allowed on infrastructure endpoints: %s", key)
            .isIn(
                EndpointSecurityClassification.PUBLIC,
                EndpointSecurityClassification.INFRASTRUCTURE_AUTHENTICATED);
        assertThat(exemption.pathPattern())
            .as(
                "Wildcard exemption must stay under managed infrastructure prefixes"
                    + " (RG-ID-INC-05-004): %s",
                key)
            .matches("^/(actuator|api-docs|swagger-ui)(/|$).*");
      }
    }

    assertThat(registryKeys)
        .as(
            "Every non-PROTECTED catalog endpoint must have an individual exemption"
                + " (ASP-ID-INC-05-005)")
        .containsExactlyInAnyOrderElementsOf(exemptedEndpoints.keySet());
  }

  @Test
  void actuatorConfigurationShouldNeverExposeSensitiveEndpointsOrEnvDetails() {
    YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new ClassPathResource("application.yaml"));
    Properties props = yaml.getObject();

    assertThat(props).isNotNull();
    assertThat(props.getProperty("management.endpoints.web.exposure.include"))
        .isEqualTo("health,info,metrics,prometheus");
    assertThat(props.getProperty("management.endpoint.health.show-details")).isEqualTo("never");
    assertThat(props.getProperty("management.info.env.enabled")).isEqualTo("false");
  }

  private static List<DiscoveredEndpoint> discoverAllRestEndpoints() throws ClassNotFoundException {
    ClassPathScanningCandidateComponentProvider scanner =
        new ClassPathScanningCandidateComponentProvider(false);
    scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

    List<DiscoveredEndpoint> endpoints = new ArrayList<>();
    for (BeanDefinition bd : scanner.findCandidateComponents("fr.ece.identity_service")) {
      Class<?> clazz = Class.forName(bd.getBeanClassName());
      String codeLocation =
          clazz.getProtectionDomain().getCodeSource() != null
              ? clazz.getProtectionDomain().getCodeSource().getLocation().getPath()
              : "";
      if (codeLocation.contains("test-classes")) {
        continue;
      }
      RequestMapping classMapping =
          AnnotatedElementUtils.findMergedAnnotation(clazz, RequestMapping.class);
      String basePath =
          classMapping != null && classMapping.path().length > 0 ? classMapping.path()[0] : "";

      for (Method method : clazz.getDeclaredMethods()) {
        RequestMapping mapping =
            AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
        if (mapping == null) {
          continue;
        }
        String subPath = mapping.path().length > 0 ? mapping.path()[0] : "";
        String fullPath = basePath + subPath;
        for (RequestMethod rm : mapping.method()) {
          endpoints.add(
              new DiscoveredEndpoint(HttpMethod.valueOf(rm.name()), fullPath, clazz, method));
        }
      }
    }
    return endpoints;
  }

  private static Map<String, String> collectPermissionConstantNamesByValue() {
    Map<String, String> namesByValue = new HashMap<>();
    for (Field field : PermissionCode.class.getDeclaredFields()) {
      if (field.getType() == String.class) {
        try {
          namesByValue.put((String) field.get(null), field.getName());
        } catch (IllegalAccessException ex) {
          throw new IllegalStateException("Unable to read PermissionCode constant", ex);
        }
      }
    }
    return namesByValue;
  }
}
