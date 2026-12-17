package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate intégrité module Audit ({@code ASP-ID-INC-19-032..042}, {@code WP-ID-068}) :
 * append-only V21, catalogue des actions, sanitizer secrets, absence d'endpoint de lecture et
 * auto-audit des purges.
 */
class AuditIntegrityGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path MIGRATION =
      ROOT.resolve("src/main/resources/db/migration/V21__audit_entry_append_only.sql");
  private static final Path ENTITY =
      ROOT.resolve("src/main/java/fr/ece/identity_service/audit/entities/AuditEntry.java");
  private static final Path PROVIDER =
      ROOT.resolve(
          "src/main/java/fr/ece/identity_service/audit/services/providers/"
              + "AuditServiceProvider.java");
  private static final Path SANITIZER =
      ROOT.resolve("src/main/java/fr/ece/identity_service/audit/services/AuditDataSanitizer.java");
  private static final Path CATALOGUE =
      ROOT.resolve("docs/contrats/audit/catalogue-actions-audit.md");
  private static final Path AUDIT_MODULE =
      ROOT.resolve("src/main/java/fr/ece/identity_service/audit");

  @Test
  void v21MustEnforceAppendOnlyWithPurgeGuc() throws IOException {
    assertThat(MIGRATION).exists();
    String sql = Files.readString(MIGRATION);

    assertThat(sql)
        .as(
            "Trigger BEFORE UPDATE OR DELETE, UPDATE toujours interdit, DELETE sous GUC (INC-19-033)")
        .contains("BEFORE UPDATE OR DELETE")
        .contains("audit_entry_guard")
        .contains("append-only")
        .contains("aspen.audit_purge")
        .contains("restrict_violation");
  }

  @Test
  void auditEntityMustBeFullyImmutable() throws IOException {
    String entity = Files.readString(ENTITY);
    long immutableColumns = entity.lines().filter(l -> l.contains("updatable = false")).count();

    assertThat(entity).doesNotContain("updatable = true");
    assertThat(immutableColumns)
        .as("Tous les champs persistés doivent être updatable=false")
        .isGreaterThanOrEqualTo(10);
  }

  @Test
  void providerMustSetPurgeGucAndSelfAuditRetentionPurge() throws IOException {
    String provider = Files.readString(PROVIDER);

    assertThat(provider)
        .as("SET LOCAL avant DELETE + marqueur AUDIT_RETENTION_PURGE (INC-19-040/042)")
        .contains("SET LOCAL aspen.audit_purge = 'on'")
        .contains("AUDIT_RETENTION_PURGE")
        .contains("deletedCount")
        .contains("JdbcTemplate");
  }

  @Test
  void sanitizerMustKeepSecretBlacklistAndWhitelist() throws IOException {
    String sanitizer = Files.readString(SANITIZER);

    assertThat(sanitizer)
        .as("Liste blanche + fragments interdits + masquage Bearer/JWT (INC-19-037/038)")
        .contains("ALLOWED_FIELDS")
        .contains("FORBIDDEN_KEY_FRAGMENTS")
        .contains("password")
        .contains("token")
        .contains("secret")
        .contains("BEARER_OR_JWT_PATTERN")
        .contains("[REDACTED]");
  }

  @Test
  void auditModuleMustExposeNoReadEndpoint() throws IOException {
    try (Stream<Path> files = Files.walk(AUDIT_MODULE)) {
      assertThat(files.map(p -> p.getFileName().toString()).filter(n -> n.contains("Controller")))
          .as("audit_entry ne doit avoir aucun endpoint REST (INC-19-041)")
          .isEmpty();
    }
  }

  @Test
  void catalogueMustDocumentActionsCategoriesAccessAndCorrelation() throws IOException {
    assertThat(CATALOGUE).exists();
    String doc = Files.readString(CATALOGUE);

    assertThat(doc)
        .as("Catalogue actions + catégories de données + accès + corrélation (INC-19-032/036/037)")
        .contains("IDENTITY_CREATE")
        .contains("ADMIN_SESSION_REVOKE")
        .contains("AUDIT_RETENTION_PURGE")
        .contains("ALLOWED_FIELDS")
        .contains("append-only")
        .contains("correlation_id")
        .contains("aucun endpoint REST");
  }
}
