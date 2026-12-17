package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate conteneurisation & déploiement ({@code ASP-ID-INC-20-021/025..036}, {@code
 * WP-ID-076/077}) : Dockerfile durci non-root, Compose intégré, smoke tests, garde production et
 * documentation de rollback.
 */
class ContainerizationGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path DOCKERFILE = ROOT.resolve("Dockerfile");
  private static final Path DOCKERIGNORE = ROOT.resolve(".dockerignore");
  private static final Path COMPOSE = ROOT.resolve("docker-compose.yml");
  private static final Path SMOKE = ROOT.resolve("scripts/smoke-test.sh");
  private static final Path DEPLOY = ROOT.resolve("scripts/deploy.sh");
  private static final Path DEPLOY_DOC = ROOT.resolve("docs/DEPLOYMENT.md");
  private static final Path TRIVYIGNORE = ROOT.resolve(".trivyignore");

  @Test
  void dockerfileMustBeHardenedAndNonRoot() throws IOException {
    assertThat(DOCKERFILE).exists();
    String dockerfile = Files.readString(DOCKERFILE);

    assertThat(dockerfile)
        .as("Multi-stage build, pinned base images, non-root user, healthcheck (INC-20-025..027)")
        .contains("AS build")
        .contains("AS runtime")
        .contains("@sha256:")
        .contains("USER aspen")
        .contains("HEALTHCHECK")
        .contains("EXPOSE 8080")
        .contains("ENTRYPOINT [\"java\", \"-jar\"");
    assertThat(dockerfile).doesNotContain("USER root").doesNotContain("ADD http");
  }

  @Test
  void dockerignoreMustExcludeSecretsAndBuildArtifacts() throws IOException {
    assertThat(DOCKERIGNORE).exists();
    String ignore = Files.readString(DOCKERIGNORE);
    assertThat(ignore).contains(".git").contains("target/").contains(".env").contains("Dockerfile");
  }

  @Test
  void composeMustProvideHardenedApplicationService() throws IOException {
    assertThat(COMPOSE).exists();
    String compose = Files.readString(COMPOSE);

    assertThat(compose)
        .as("Integrated app service behind 'app' profile (INC-20-028)")
        .contains("identity-service:")
        .contains("profiles:")
        .contains("depends_on:")
        .contains("service_healthy")
        .contains("read_only: true")
        .contains("no-new-privileges")
        .contains("tmpfs:")
        .contains("/actuator/health/liveness");
  }

  @Test
  void deployScriptsMustExistAndGuardProduction() throws IOException {
    assertThat(SMOKE).exists();
    assertThat(DEPLOY).exists();

    String smoke = Files.readString(SMOKE);
    assertThat(smoke)
        .contains("/actuator/health/liveness")
        .contains("/actuator/health/readiness")
        .contains("smoke-test")
        .contains("FAILURES");

    String deploy = Files.readString(DEPLOY);
    assertThat(deploy)
        .as("Explicit production validation (INC-20-036)")
        .contains("DEPLOY_TARGET")
        .contains("DEPLOY_CONFIRM")
        .contains("I_UNDERSTAND")
        .contains("prod")
        .contains("smoke-test.sh");
  }

  @Test
  void deploymentDocMustCoverVersioningMigrationsRollbackAndScan() throws IOException {
    assertThat(DEPLOY_DOC).exists();
    assertThat(TRIVYIGNORE).exists();

    String doc = Files.readString(DEPLOY_DOC);
    assertThat(doc)
        .contains("git describe")
        .contains("EXPAND_CONTRACT")
        .contains("Rollback")
        .contains("smoke")
        .contains("Trivy")
        .contains("DEPLOY_CONFIRM")
        .contains("Flyway");
  }
}
