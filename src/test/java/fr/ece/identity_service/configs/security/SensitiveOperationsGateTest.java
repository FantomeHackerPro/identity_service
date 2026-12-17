package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.security.EndpointSecurityCatalog.EndpointEntry;
import fr.ece.identity_service.configs.security.SensitiveOperationsCatalog.SensitiveOperation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/**
 * Quality Gate opérations sensibles ({@code ASP-ID-INC-13-001/002}, {@code RG-ID-INC-13-001/002},
 * {@code WP-ID-034}, {@code CA-ID-INC-13-001/002/003}) : tout endpoint catalogué sensible existe
 * dans {@link EndpointSecurityCatalog} avec la même permission ; la criticité porte la bonne borne
 * de fraîcheur ; le contrat {@code operations-sensibles-v1.0} est complet et enregistré.
 */
class SensitiveOperationsGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path CONTRATS = ROOT.resolve("docs/contrats");
  private static final Path CONTRACT_DOC = CONTRATS.resolve("operations-sensibles-v1.0.md");
  private static final Path REGISTRY = CONTRATS.resolve("TESTS_CONTRACTUELS.md");

  @Test
  void everySensitiveOperationMustMatchARealCataloguedEndpoint() {
    for (SensitiveOperation op : SensitiveOperationsCatalog.SENSITIVE_OPERATIONS) {
      EndpointEntry endpoint =
          EndpointSecurityCatalog.findRestEndpoint(op.method(), op.pathPattern())
              .orElseThrow(
                  () ->
                      new AssertionError(
                          "Opération sensible sans endpoint catalogue : "
                              + op.method()
                              + " "
                              + op.pathPattern()));
      assertThat(endpoint.requiredPolicyOrPermission())
          .as("Permission/portée divergente pour %s", op.key())
          .isEqualTo(op.requiredPermissionOrScope());
      assertThat(endpoint.ownerModule())
          .as("Module propriétaire divergent pour %s", op.key())
          .isEqualTo(op.ownerModule());
    }
  }

  @Test
  void operationKeysMustBeUniqueAndCriticalityMustDriveFreshnessBound() {
    Set<String> keys = new HashSet<>();
    for (SensitiveOperation op : SensitiveOperationsCatalog.SENSITIVE_OPERATIONS) {
      assertThat(keys).as("Clé sensible dupliquée : %s", op.key()).doesNotContain(op.key());
      keys.add(op.key());

      Duration expected =
          switch (op.criticality()) {
            case MEDIUM -> Duration.ofMinutes(30);
            case HIGH -> Duration.ofMinutes(5);
            case CRITICAL -> Duration.ofMinutes(2);
          };
      assertThat(op.criticality().maxAuthFreshness())
          .as("Fraîcheur incohérente avec RG-ID-INC-13-008..010 pour %s", op.key())
          .isEqualTo(expected);
      assertThat(op.summary()).as("Résumé manquant pour %s", op.key()).isNotBlank();
    }
    assertThat(SensitiveOperationsCatalog.SENSITIVE_OPERATIONS).isNotEmpty();
    assertThat(
            SensitiveOperationsCatalog.SENSITIVE_OPERATIONS.stream()
                .map(SensitiveOperation::criticality)
                .distinct()
                .count())
        .as("Les trois niveaux de criticité doivent être représentés")
        .isEqualTo(3);
  }

  @Test
  void contractDocMustListEverySensitiveOperationAndBeRegistered() throws IOException {
    assertThat(Files.exists(CONTRACT_DOC))
        .as("Contrat %s absent", CONTRACT_DOC.getFileName())
        .isTrue();
    String doc = Files.readString(CONTRACT_DOC);
    assertThat(doc).contains(SensitiveOperationsCatalog.CONTRACT_VERSION);
    for (SensitiveOperation op : SensitiveOperationsCatalog.SENSITIVE_OPERATIONS) {
      assertThat(doc)
          .as("Opération %s absente du contrat operations-sensibles-v1.0", op.key())
          .contains(op.key())
          .contains(op.pathPattern());
    }
    for (String rule :
        new String[] {
          "RG-ID-INC-13-001", "RG-ID-INC-13-006", "RG-ID-INC-13-008", "RG-ID-INC-13-010"
        }) {
      assertThat(doc).as("Règle %s non citée dans le contrat", rule).contains(rule);
    }

    String registry = Files.readString(REGISTRY);
    assertThat(registry)
        .as("Contrat opérations sensibles non enregistré dans TESTS_CONTRACTUELS.md")
        .contains("operations-sensibles-v1.0.md");
  }

  @Test
  void everyAdminWriteEndpointMustBeClassifiedSensitive() {
    // RG-ID-INC-13-001/002 : toute opération d'écriture exposée sous /api/v1/admin/ engage la
    // sécurité du compte et doit figurer au catalogue des opérations sensibles.
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      boolean isWrite =
          entry.method() == HttpMethod.POST
              || entry.method() == HttpMethod.PUT
              || entry.method() == HttpMethod.PATCH
              || entry.method() == HttpMethod.DELETE;
      if (isWrite && entry.pathPattern().startsWith("/api/v1/admin/")) {
        assertThat(SensitiveOperationsCatalog.findByEndpoint(entry.method(), entry.pathPattern()))
            .as(
                "Endpoint admin non classé sensible (RG-ID-INC-13-001) : %s %s",
                entry.method(), entry.pathPattern())
            .isPresent();
      }
    }
  }

  @Test
  void criticalOperationsMustRemainAnchored() {
    // Régression : les opérations les plus critiques ne doivent jamais sortir du catalogue.
    assertThat(
            SensitiveOperationsCatalog.findByEndpoint(
                    HttpMethod.PATCH, "/api/v1/identities/me/email")
                .map(SensitiveOperation::criticality))
        .contains(SensitiveOperationCriticality.CRITICAL);
    assertThat(
            SensitiveOperationsCatalog.findByEndpoint(
                    HttpMethod.DELETE, "/api/v1/admin/identities/{id}")
                .map(SensitiveOperation::criticality))
        .contains(SensitiveOperationCriticality.CRITICAL);
    assertThat(SensitiveOperationsCatalog.findByKey("account.identity.delete")).isPresent();
  }
}
