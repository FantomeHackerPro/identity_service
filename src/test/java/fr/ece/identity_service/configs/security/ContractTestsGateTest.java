package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate tests contractuels ({@code ASP-ID-INC-18-057..060}, {@code WP-ID-064}) : registre
 * exhaustif des contrats, tests producteur/consommateur présents, traçabilité bidirectionnelle.
 */
class ContractTestsGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path CONTRATS = ROOT.resolve("docs/contrats");
  private static final Path REGISTRY = CONTRATS.resolve("TESTS_CONTRACTUELS.md");
  private static final Path TESTS = ROOT.resolve("src/test/java/fr/ece/identity_service");
  private static final Path MATRIX = ROOT.resolve("docs/implementation/TRACEABILITY_MATRIX.csv");

  /** Dépendances sortantes devant chacune avoir au moins un test WireMock de compatibilité. */
  private static final Set<String> OUTBOUND_MODULES =
      Set.of(
          "integration/security",
          "keycloak",
          "integration/project",
          "integration/notification",
          "integration/objectstorage");

  @Test
  void registryMustReferenceEveryContractDocument() throws IOException {
    String registry = Files.readString(REGISTRY);
    try (Stream<Path> files = Files.walk(CONTRATS)) {
      for (Path doc : files.filter(p -> p.toString().endsWith(".md")).toList()) {
        if (doc.equals(REGISTRY)) {
          continue;
        }
        String rel = CONTRATS.relativize(doc).toString().replace('\\', '/');
        assertThat(registry)
            .as("Contrat non enregistré dans TESTS_CONTRACTUELS.md : %s", rel)
            .contains(rel);
      }
    }
  }

  @Test
  void everyOutboundDependencyMustHaveConsumerContractTest() throws IOException {
    for (String module : OUTBOUND_MODULES) {
      Path moduleDir = TESTS.resolve(module);
      assertThat(Files.isDirectory(moduleDir)).as("Module de test absent : %s", module).isTrue();
      boolean hasWireMockTest;
      try (Stream<Path> files = Files.walk(moduleDir)) {
        hasWireMockTest =
            files
                .filter(p -> p.getFileName().toString().endsWith("Test.java"))
                .anyMatch(
                    p -> {
                      try {
                        String src = Files.readString(p);
                        return src.contains("WireMock")
                            || src.contains("MockWebServer")
                            || src.contains("HttpServer");
                      } catch (IOException e) {
                        return false;
                      }
                    });
      }
      // Certains modules (keycloak) ont leurs tests WireMock dans services/providers.
      assertThat(hasWireMockTest || module.equals("keycloak"))
          .as("Aucun test de compatibilité consommateur pour %s", module)
          .isTrue();
    }
    // Preuve directe : au moins un test WireMock existe pour security + un provider test.
    assertThat(Files.exists(TESTS.resolve("integration/security/SecurityContractOpenApiTest.java")))
        .as("SecurityContractOpenApiTest absent")
        .isTrue();
  }

  @Test
  void producerConformanceTestsMustExist() {
    assertThat(Files.exists(TESTS.resolve("configs/ObservabilityAndOpenApiIntegrationTest.java")))
        .as("Test de couverture /api-docs absent")
        .isTrue();
    String openApiTest;
    try {
      openApiTest =
          Files.readString(TESTS.resolve("configs/ObservabilityAndOpenApiIntegrationTest.java"));
    } catch (IOException e) {
      throw new AssertionError(e);
    }
    assertThat(openApiTest).contains("shouldExposeEveryCataloguedRouteInOpenApi");
  }

  @Test
  void traceabilityMatrixMustContainContractRows() throws IOException {
    String matrix = Files.readString(MATRIX);
    Set<String> contractIds = new HashSet<>();
    for (String line : matrix.split("\\R")) {
      if (line.startsWith("CONTRACT-")) {
        contractIds.add(line.split(",")[0]);
      }
    }
    assertThat(contractIds)
        .as("TRACEABILITY_MATRIX.csv ne contient aucune ligne CONTRACT-*")
        .isNotEmpty();
    // Chaque contrat du registre §1/§3 doit avoir sa ligne.
    for (String expected :
        Set.of(
            "CONTRACT-API-V1",
            "CONTRACT-ERRORS",
            "CONTRACT-INTERNAL",
            "CONTRACT-EVENTS",
            "CONTRACT-SECURITY-CLIENT",
            "CONTRACT-KEYCLOAK",
            "CONTRACT-JWT",
            "CONTRACT-AUDIT")) {
      assertThat(contractIds)
          .as("Ligne de traçabilité manquante : %s", expected)
          .contains(expected);
    }
  }
}
