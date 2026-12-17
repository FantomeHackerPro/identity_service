package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.security.EndpointSecurityCatalog.EndpointEntry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate compatibilité Frontend ({@code ASP-ID-INC-18-052..056}, {@code WP-ID-063}, {@code
 * CA-ID-INC-18-051..056}) : chaque route consommée par {@code aspen-frontend} (inventaire figé dans
 * {@code docs/contrats/frontend-compatibilite.md}) existe dans {@link EndpointSecurityCatalog} ;
 * les contrats plateforme sont enregistrés et cohérents.
 */
class FrontendCompatibilityGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path CONTRATS = ROOT.resolve("docs/contrats");
  private static final Path FRONTEND_CONTRACT = CONTRATS.resolve("frontend-compatibilite.md");
  private static final Path REGISTRY = CONTRATS.resolve("TESTS_CONTRACTUELS.md");
  private static final Path MAIN = ROOT.resolve("src/main/java/fr/ece/identity_service");

  private static final Pattern ROUTE_ROW =
      Pattern.compile("\\|\\s*(GET|POST|PATCH|PUT|DELETE)\\s*\\|\\s*`(/api/v1/[^`]+)`\\s*\\|");

  private static final Set<String> PLATFORM_CONTRACT_DOCS =
      Set.of(
          "frontend-compatibilite.md",
          "suivi-operations-async.md",
          "openapi-versioning.md",
          "appels-sortants.md");

  private static final Set<String> CORRELATION_CLIENT_SOURCES =
      Set.of(
          "configs/SecurityClientConfiguration.java",
          "configs/OutboundServiceAuthConfiguration.java",
          "integration/notification/services/providers/NotificationPreferenceServiceProvider.java",
          "integration/objectstorage/services/providers/ObjectStorageServiceProvider.java",
          "integration/project/services/providers/ProjectMembershipServiceProvider.java",
          "keycloak/services/providers/KeycloakAdminServiceProvider.java");

  @Test
  void everyFrontendConsumedRouteMustExistInSecurityCatalog() throws IOException {
    Set<String> catalogKeys = new HashSet<>();
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      catalogKeys.add(entry.method().name() + " " + entry.pathPattern());
    }

    String doc = section(Files.readString(FRONTEND_CONTRACT), "## 1.", "## 2.");
    Matcher matcher = ROUTE_ROW.matcher(doc);
    Set<String> consumed = new HashSet<>();
    while (matcher.find()) {
      consumed.add(matcher.group(1) + " " + matcher.group(2));
    }
    assertThat(consumed).as("Inventaire frontend vide ou non parsable").isNotEmpty();
    for (String route : consumed) {
      assertThat(catalogKeys)
          .as("Route consommée par le frontend absente du catalogue : %s", route)
          .contains(route);
    }
  }

  @Test
  void platformContractDocsMustBeRegisteredInContractTestsRegistry() throws IOException {
    String registry = Files.readString(REGISTRY);
    for (String doc : PLATFORM_CONTRACT_DOCS) {
      assertThat(registry)
          .as("Contrat plateforme non enregistré dans TESTS_CONTRACTUELS.md : %s", doc)
          .contains(doc);
    }
  }

  @Test
  void asyncOperationsContractMustReferenceRealCataloguedEndpoints() throws IOException {
    String doc = Files.readString(CONTRATS.resolve("suivi-operations-async.md"));
    Set<String> catalogKeys = new HashSet<>();
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      catalogKeys.add(entry.method().name() + " " + entry.pathPattern());
    }
    for (String[] expected :
        new String[][] {
          {"GET", "/api/v1/admin/account-operations"},
          {"POST", "/api/v1/admin/account-operations/{id}/retry"}
        }) {
      String route = expected[0] + " " + expected[1];
      assertThat(doc).as("Endpoint async absent du contrat : %s", route).contains(expected[1]);
      assertThat(catalogKeys).as("Endpoint async non catalogué : %s", route).contains(route);
    }
    for (String status : Set.of("PENDING", "PROCESSING", "COMPLETED", "FAILED", "CANCELLED")) {
      assertThat(doc).as("Statut OperationStatus absent du contrat : %s", status).contains(status);
    }
  }

  @Test
  void openApiAndOutboundDocsMustStateVersioningAndPropagationRules() throws IOException {
    String openApi = Files.readString(CONTRATS.resolve("openapi-versioning.md"));
    assertThat(openApi).contains("/api/v1").contains("info.version");

    String outbound = Files.readString(CONTRATS.resolve("appels-sortants.md"));
    assertThat(outbound)
        .contains("OutboundCallExecutor")
        .contains("X-Correlation-Id")
        .contains("aspen.outbound.calls");
  }

  @Test
  void everyOutboundHttpClientMustPropagateCorrelationId() throws IOException {
    for (String relative : CORRELATION_CLIENT_SOURCES) {
      String source = Files.readString(MAIN.resolve(relative));
      assertThat(source)
          .as("CorrelationIdPropagationInterceptor absent de %s", relative)
          .contains("CorrelationIdPropagationInterceptor");
    }
  }

  @Test
  void frontendContractMustCoverErrorContractAndAsyncTracking() throws IOException {
    String doc = Files.readString(FRONTEND_CONTRACT);
    assertThat(doc)
        .contains("401")
        .contains("403")
        .contains("503")
        .contains("suivi-operations-async.md")
        .contains("openapi-versioning.md");
  }

  private static String section(String doc, String startMarker, String endMarker) {
    int start = doc.indexOf(startMarker);
    int end = doc.indexOf(endMarker, start + startMarker.length());
    assertThat(start).as("Section %s introuvable", startMarker).isGreaterThanOrEqualTo(0);
    assertThat(end).as("Section %s sans borne %s", startMarker, endMarker).isGreaterThan(start);
    return doc.substring(start, end);
  }
}
