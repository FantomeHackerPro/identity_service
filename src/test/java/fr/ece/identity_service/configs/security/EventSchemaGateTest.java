package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.session.services.KeycloakEventCatalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate schémas événementiels ({@code ASP-ID-INC-18-049/050}, {@code WP-ID-062}) : versions
 * machine↔document, {@code contractVersion} dans le snapshot inbox, détection de version
 * incompatible, registre consolidé.
 */
class EventSchemaGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path DOCS = ROOT.resolve("docs/contrats");
  private static final Path REGISTRY = DOCS.resolve("evenements/registre-schemas-evenements.md");
  private static final Path SYNC_PROVIDER =
      ROOT.resolve(
          "src/main/java/fr/ece/identity_service/session/services/providers/SessionSyncServiceProvider.java");

  @Test
  void catalogueVersionMustMatchContractDocument() throws IOException {
    String doc = Files.readString(DOCS.resolve("synchronisation/catalogue-evenements-keycloak.md"));
    assertThat(doc)
        .as(
            "Le document doit porter la version machine %s",
            KeycloakEventCatalogue.CATALOGUE_VERSION)
        .contains(KeycloakEventCatalogue.CATALOGUE_VERSION);
    assertThat(KeycloakEventCatalogue.CATALOGUE_VERSION)
        .matches("evenements-keycloak-v\\d+\\.\\d+");
  }

  @Test
  void inboxSnapshotMustCarryContractVersionAndDetectIncompatibleMajor() throws IOException {
    String source = Files.readString(SYNC_PROVIDER);
    assertThat(source)
        .as("payloadMap doit persister contractVersion")
        .contains("contractVersion")
        .contains("CATALOGUE_VERSION");
    assertThat(source)
        .as("normalizedFromPayload doit rejeter un majeur incompatible")
        .contains("contractMajor")
        .contains("incompatible contract version");
  }

  @Test
  void everyReferencedContractMustExistWithVersionedHeader() throws IOException {
    String registry = Files.readString(REGISTRY);
    // Chaque ligne du tableau §1 doit référencer un document existant et versionné.
    Pattern row =
        Pattern.compile("\\|[^|`]*\\| `([a-z0-9-]+-v\\d+\\.\\d+)` \\| `([^`]+\\.md)` \\|");
    Matcher m = row.matcher(registry);
    int found = 0;
    while (m.find()) {
      found++;
      Path doc =
          DOCS.resolve(
              m.group(2)
                  .replace("synchronisation/", "synchronisation/")
                  .replace("audit/", "audit/"));
      assertThat(Files.exists(doc)).as("Document de contrat introuvable : %s", m.group(2)).isTrue();
      String content = Files.readString(doc);
      assertThat(content)
          .as("%s ne porte pas la version %s", m.group(2), m.group(1))
          .contains(m.group(1));
    }
    assertThat(found)
        .as("Aucun contrat versionné référencé dans le registre")
        .isGreaterThanOrEqualTo(5);
  }

  @Test
  void registryMustDocumentEnvelopeAndVersioningRules() throws IOException {
    String doc = Files.readString(REGISTRY);
    for (String section :
        List.of(
            "## 1. Contrats référencés",
            "## 2. Enveloppe harmonisée",
            "## 3. Versioning",
            "## 4. Garanties transverses",
            "contractVersion",
            "dedupKey",
            "occurredAt",
            "correlationId")) {
      assertThat(doc).as("Section/champ manquant : %s", section).contains(section);
    }
  }
}
