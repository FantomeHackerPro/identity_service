package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.security.EndpointSecurityCatalog.EndpointEntry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate interfaces internes ({@code ASP-ID-INC-18-025..036}, {@code WP-ID-061}) : garde
 * service sur chaque route interne, validateurs JWT, fail-closed décision, absence de récursion
 * Security, résilience sortante activée.
 */
class InternalInterfacesGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path MAIN = ROOT.resolve("src/main/java/fr/ece/identity_service");
  private static final Path DOC = ROOT.resolve("docs/contrats/interfaces-internes.md");

  @Test
  void everyInternalRouteMustBeGuardedByServiceClientCheck() throws IOException {
    List<EndpointEntry> internal =
        EndpointSecurityCatalog.REST_ENDPOINTS.stream()
            .filter(e -> e.pathPattern().startsWith("/api/v1/internal/"))
            .toList();
    assertThat(internal).as("Aucune route interne cataloguée").isNotEmpty();

    // Reconstruit les routes exposées par les *Internal*RestController (base @RequestMapping +
    // @XxxMapping méthode) et exige la garde sur chacun.
    Set<String> discovered = new HashSet<>();
    try (var files = Files.walk(MAIN)) {
      for (Path controller :
          files
              .filter(
                  p ->
                      p.getFileName().toString().contains("Internal")
                          && p.getFileName().toString().endsWith("RestController.java"))
              .toList()) {
        String source = Files.readString(controller);
        assertThat(source)
            .as(
                "%s : contrôleur interne sans requireAllowedServiceClient",
                controller.getFileName())
            .contains("requireAllowedServiceClient");
        String base = extractMapping(source, "RequestMapping");
        Matcher mm =
            Pattern.compile("@(Get|Post|Put|Patch|Delete)Mapping\\(\\s*\"([^\"]*)\"")
                .matcher(source);
        while (mm.find()) {
          discovered.add(base + mm.group(2));
        }
      }
    }
    for (EndpointEntry entry : internal) {
      assertThat(discovered)
          .as("Route interne cataloguée sans contrôleur : %s", entry.pathPattern())
          .contains(entry.pathPattern());
    }
  }

  @Test
  void jwtValidationChainMustIncludeAudienceAndClaimsValidators() throws IOException {
    String securityConfig = Files.readString(MAIN.resolve("configs/security/SecurityConfig.java"));
    assertThat(securityConfig)
        .contains("AudienceJwtValidator")
        .contains("JwtClaimsValidator")
        .contains("createDefaultWithIssuer");
  }

  @Test
  void authorizationDecisionMustBeFailClosed() throws IOException {
    String response =
        Files.readString(
            MAIN.resolve("integration/security/dtos/response/AuthorizationDecisionResponse.java"));
    assertThat(response)
        .as("isAllowed() doit n'accepter que ALLOW littéral")
        .contains("decision == Decision.ALLOW");
  }

  @Test
  void internalControllersMustNotCallSecurityDecisionService() throws IOException {
    List<Path> internalControllers =
        List.of(
            MAIN.resolve("account/controllers/api/InternalPermissionsRestController.java"),
            MAIN.resolve("session/controllers/api/InternalSessionEventRestController.java"));
    for (Path controller : internalControllers) {
      assertThat(Files.exists(controller)).as("%s absent", controller).isTrue();
      String source = Files.readString(controller);
      assertThat(source)
          .as("%s : récursion Security interdit sur endpoint interne", controller.getFileName())
          .doesNotContain("SecurityServiceClient")
          .doesNotContain("SecurityDecisionService");
    }
  }

  @Test
  void outboundResilienceMustBeEnabledByDefault() throws IOException {
    String yaml = Files.readString(ROOT.resolve("src/main/resources/application.yaml"));
    assertThat(yaml)
        .contains("OUTBOUND_RESILIENCE_ENABLED:true")
        .contains("OUTBOUND_FAILURE_THRESHOLD")
        .contains("OUTBOUND_CIRCUIT_OPEN_DURATION");
  }

  @Test
  void internalInterfacesDocMustCoverAllTopics() throws IOException {
    String doc = Files.readString(DOC);
    for (String section :
        List.of(
            "## 1. Classification",
            "## 2. Audiences",
            "## 3. Permissions",
            "## 4. Authentification technique",
            "## 5. Preuve utilisateur",
            "## 6. Exemptions",
            "## 7. Contrat de décision",
            "## 8. Contextes",
            "## 9. Restriction",
            "## 10. Opérations sensibles",
            "## 11. Fail-closed")) {
      assertThat(doc).as("Section manquante : %s", section).contains(section);
    }
  }

  private static String extractMapping(String source, String annotation) {
    Matcher m = Pattern.compile("@" + annotation + "\\(\\s*\"([^\"]+)\"").matcher(source);
    return m.find() ? m.group(1) : "";
  }
}
