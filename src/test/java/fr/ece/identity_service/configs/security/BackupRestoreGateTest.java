package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate sauvegardes / exploitation ({@code ASP-ID-INC-20-049..059}, {@code WP-ID-079/080}) :
 * scripts backup/restore gardés, chiffrement GPG, PITR documenté, anti-résurrection implémentée et
 * documentation d'exploitation/incidents/sinistre.
 */
class BackupRestoreGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path BACKUP = ROOT.resolve("scripts/backup.sh");
  private static final Path RESTORE = ROOT.resolve("scripts/restore.sh");
  private static final Path DOC = ROOT.resolve("docs/BACKUP_RESTORE.md");
  private static final Path OPS = ROOT.resolve("docs/OPERATIONS.md");
  private static final Path ALERTS = ROOT.resolve("docs/observabilite/alertes-prometheus.yml");
  private static final Path RUNBOOK =
      ROOT.resolve("docs/observabilite/runbook-identity-service.md");
  private static final Path PROVIDER =
      ROOT.resolve(
          "src/main/java/fr/ece/identity_service/keycloak/services/providers/"
              + "KeycloakAdminServiceProvider.java");
  private static final Path RECONCILIATION =
      ROOT.resolve(
          "src/main/java/fr/ece/identity_service/identity/services/providers/"
              + "ReconciliationServiceProvider.java");

  @Test
  void backupScriptMustProduceChecksummedDumpWithRetentionAndOptionalEncryption()
      throws IOException {
    assertThat(BACKUP).exists();
    String script = Files.readString(BACKUP);

    assertThat(script)
        .as(
            "pg_dump custom compressé, manifeste SHA-256, rétention, chiffrement GPG optionnel (INC-20-050/052)")
        .contains("pg_dump")
        .contains("--format=custom")
        .contains("sha256sum")
        .contains("BACKUP_RETENTION")
        .contains("BACKUP_GPG_RECIPIENT")
        .contains("gpg")
        .contains(".manifest");
    assertThat(script)
        .as("Le dump en clair ne doit pas être conservé quand le chiffrement est actif")
        .contains("rm -f \"$DUMP_FILE\"");
  }

  @Test
  void restoreScriptMustBeGuardedAgainstAccidentalDestructiveRun() throws IOException {
    assertThat(RESTORE).exists();
    String script = Files.readString(RESTORE);

    assertThat(script)
        .as("Confirmation explicite + garde profil prod + pg_restore --clean (INC-20-053)")
        .contains("--confirm")
        .contains("RESTORE_CONFIRM")
        .contains("DEPLOY_CONFIRM")
        .contains("pg_restore")
        .contains("--clean")
        .contains("--exit-on-error");
  }

  @Test
  void backupDocMustCoverRpoRtoPitrEncryptionAndDrills() throws IOException {
    assertThat(DOC).exists();
    String doc = Files.readString(DOC);

    assertThat(doc)
        .as(
            "RPO/RTO par composant, PITR, chiffrement/isolation, exercices de restauration (INC-20-049..053)")
        .contains("RPO")
        .contains("RTO")
        .contains("PITR")
        .contains("pgBackRest")
        .contains("GPG")
        .contains("exercice")
        .contains("INC-20-054");
  }

  @Test
  void antiResurrectionDetectionMustBeImplementedInReconciliation() throws IOException {
    assertThat(PROVIDER).exists();
    assertThat(RECONCILIATION).exists();
    String provider = Files.readString(PROVIDER);
    String reconciliation = Files.readString(RECONCILIATION);

    assertThat(provider)
        .as("countRealmUsers interroge GET /users/count (INC-20-054)")
        .contains("countRealmUsers")
        .contains("/users/count");
    assertThat(reconciliation)
        .as("Run FULL : écart remote/local → jauge + audit + revue humaine, jamais d'action auto")
        .contains("detectRemoteOnlyUsers")
        .contains("aspen.reconciliation.remote_only_users")
        .contains("remoteOnlyUsers")
        .contains("countByKeycloakUserIdIsNotNull")
        .contains("human review required");
  }

  @Test
  void operationsDocsAndAlertingMustCoverIncidentDependencyAndDrRunbook() throws IOException {
    assertThat(OPS).exists();
    String ops = Files.readString(OPS);
    String alerts = Files.readString(ALERTS);
    String runbook = Files.readString(RUNBOOK);

    assertThat(ops)
        .as("Exploitation, incidents, dépendances, sinistre (INC-20-055..058)")
        .contains("incident")
        .contains("Dependabot")
        .contains("sinistre")
        .contains("PITR");
    assertThat(alerts)
        .as("Alerte remote-only branchée sur la jauge (INC-20-054)")
        .contains("AspenRemoteOnlyUsersDetected")
        .contains("aspen_reconciliation_remote_only_users");
    assertThat(runbook).contains("remote-only").contains("INC-20-054");
  }
}
