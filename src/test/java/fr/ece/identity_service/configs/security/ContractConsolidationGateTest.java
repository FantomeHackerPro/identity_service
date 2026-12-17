package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.security.EndpointSecurityCatalog.EndpointEntry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate consolidation des contrats ({@code ASP-ID-INC-18-002..012}, {@code WP-ID-058}) :
 * versionnement URI {@code /api/v1}, nomenclature {@code identities} avec exceptions figées, et
 * registre documentaire des compatibilités.
 */
class ContractConsolidationGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path DOC = ROOT.resolve("docs/API_CONTRACTS.md");

  /** Préfixes {@code users/...} acceptés (compat ascendante — cf. API_CONTRACTS §3). */
  private static final List<String> ACCEPTED_USER_PREFIXES =
      List.of(
          "/api/v1/directory/users",
          "/api/v1/preferences/users",
          "/api/v1/professional/users",
          "/api/v1/profile-files/users",
          "/api/v1/sessions/users");

  @Test
  void everyCataloguedRouteMustStayUnderApiV1() {
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      assertThat(entry.pathPattern())
          .as("Route hors versionnement URI /api/v1 : %s", entry.pathPattern())
          .startsWith("/api/v1/");
      assertThat(entry.ownerModule())
          .as("ownerModule vide pour %s", entry.pathPattern())
          .isNotBlank();
    }
  }

  @Test
  void userNomenclatureMustUseIdentitiesExceptFrozenExceptions() {
    for (EndpointEntry entry : EndpointSecurityCatalog.REST_ENDPOINTS) {
      String path = entry.pathPattern();
      boolean hasUsersSegment = path.contains("/users");
      if (hasUsersSegment) {
        assertThat(ACCEPTED_USER_PREFIXES.stream().anyMatch(path::startsWith))
            .as("Nouveau sous-chemin /users non figé — utiliser /identities : %s", path)
            .isTrue();
      }
    }
  }

  @Test
  void contractsRegistryMustDocumentVersioningConsumersAndDeprecation() throws IOException {
    assertThat(DOC).exists();
    String doc = Files.readString(DOC);

    assertThat(doc)
        .as("Registre consolidé : classification, propriétaires, compat, dépréciation, ruptures")
        .contains("EndpointSecurityCatalog")
        .contains("/api/v1")
        .contains("identities")
        .contains("Compat ascendante")
        .contains("Dépréciation")
        .contains("rupture")
        .contains("EndpointClassificationGateTest")
        .contains("shouldExposeEveryCataloguedRouteInOpenApi");
  }
}
