package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

/**
 * Quality Gate de gouvernance Keycloak ({@code ASP-ID-INC-01-006..012}, {@code
 * RG-ID-INC-01-007..010}) : référentiel versionné présent, secrets externalisés (aucun secret
 * littéral versionné — {@code CA-ID-INC-01-007}) et invariants realm/clients cohérents avec {@link
 * KeycloakGovernanceReferential}.
 */
class KeycloakGovernanceGateTest {

  private static final Path PROJECT_ROOT = Path.of("").toAbsolutePath();
  private static final Path REFERENTIAL_DOC =
      PROJECT_ROOT.resolve(KeycloakGovernanceReferential.REFERENTIAL_DOCUMENT);

  /** Valeurs placeholders documentées tolérées dans les fichiers versionnés (jamais réelles). */
  private static final List<String> ALLOWED_LITERAL_SECRETS =
      List.of("change-me-local-only", "test-admin-secret", "changeme", "change-me");

  private static final Pattern SECRET_ASSIGNMENT =
      Pattern.compile("(?i)(secret|password)\\s*[:=]\\s*\"?([^\"\\s#]+)\"?");

  private static final List<Path> GOVERNED_FILES =
      List.of(
          PROJECT_ROOT.resolve(".env.example"),
          PROJECT_ROOT.resolve("src/main/resources/application.yaml"),
          PROJECT_ROOT.resolve("src/main/resources/application-local.yaml"),
          PROJECT_ROOT.resolve("src/main/resources/application-test.yaml"),
          PROJECT_ROOT.resolve("src/main/resources/application-staging.yaml"),
          PROJECT_ROOT.resolve("src/main/resources/application-prod.yaml"));

  @Test
  void realmReferentialDocumentMustExistAndBeVersioned() throws IOException {
    assertThat(REFERENTIAL_DOC)
        .as("Versioned realm referential must exist: %s", REFERENTIAL_DOC)
        .exists();

    String content = Files.readString(REFERENTIAL_DOC);
    assertThat(content)
        .contains(KeycloakGovernanceReferential.REFERENTIAL_VERSION)
        .contains("## 2. Catalogue des clients")
        .contains("aspen-identity-admin")
        .contains("service-auth")
        .contains("redirect")
        .contains("moindre privilège");
  }

  @Test
  void noLiteralSecretMayBeCommittedInGovernedFiles() throws IOException {
    for (Path file : GOVERNED_FILES) {
      assertThat(file).as("Governed file must exist: %s", file).exists();
      List<String> lines = Files.readAllLines(file);
      for (int i = 0; i < lines.size(); i++) {
        String line = lines.get(i);
        if (line.isBlank() || line.stripLeading().startsWith("#")) {
          continue;
        }
        Matcher matcher = SECRET_ASSIGNMENT.matcher(line);
        while (matcher.find()) {
          String value = matcher.group(2);
          assertThat(
                  value.isEmpty()
                      || value.startsWith("${")
                      || ALLOWED_LITERAL_SECRETS.contains(value))
              .as(
                  "Literal secret committed in %s line %d (CA-ID-INC-01-007): externalize via"
                      + " environment variable",
                  file.getFileName(), i + 1)
              .isTrue();
        }
      }
    }
  }

  @Test
  void applicationYamlMustMatchRealmReferentialInvariants() {
    Properties props = loadYaml("application.yaml");

    assertThat(props.getProperty("aspen.integrations.keycloak.realm"))
        .isEqualTo("${KEYCLOAK_REALM:" + KeycloakGovernanceReferential.REALM + "}");
    assertThat(props.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri"))
        .contains(KeycloakGovernanceReferential.REALM_PATH_SUFFIX);
    assertThat(props.getProperty("spring.security.oauth2.resourceserver.jwt.jwk-set-uri"))
        .contains(KeycloakGovernanceReferential.JWKS_PATH_SUFFIX);
    assertThat(props.getProperty("aspen.integrations.keycloak.admin.client-id"))
        .isEqualTo("${KEYCLOAK_ADMIN_CLIENT_ID:}");
    assertThat(props.getProperty("aspen.integrations.keycloak.admin.client-secret"))
        .isEqualTo("${KEYCLOAK_ADMIN_CLIENT_SECRET:}");
    assertThat(props.getProperty("aspen.integrations.service-auth.client-secret"))
        .isEqualTo("${SERVICE_AUTH_CLIENT_SECRET:}");
    assertThat(props.getProperty("aspen.security.internal.allowed-client-ids"))
        .contains("aspen-security-service");
  }

  @Test
  void testProfileMustNotDisableSecurityParameters() {
    Properties props = loadYaml("application-test.yaml");

    assertThat(props.getProperty("aspen.security.swagger-public")).isEqualTo("false");
    assertThat(props.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri"))
        .contains(KeycloakGovernanceReferential.REALM_PATH_SUFFIX);
    assertThat(props.getProperty("aspen.integrations.keycloak.realm"))
        .isEqualTo(KeycloakGovernanceReferential.REALM);
  }

  private static Properties loadYaml(String resource) {
    YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new ClassPathResource(resource));
    Properties props = yaml.getObject();
    if (props == null) {
      throw new UncheckedIOException(new IOException("Unable to load yaml resource " + resource));
    }
    return props;
  }
}
