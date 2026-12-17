package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.exception.ErrorCode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate contrats d'erreur ({@code ASP-ID-INC-18-019..024}, {@code WP-ID-060}) : négociation
 * RFC 9457, compat historique, catalogue des codes, challenge 401, normalisation des dépendances,
 * absence de fuite de détails internes.
 */
class ErrorContractGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path EXCEPTION_DIR =
      ROOT.resolve("src/main/java/fr/ece/identity_service/configs/exception");
  private static final Path SECURITY_DIR =
      ROOT.resolve("src/main/java/fr/ece/identity_service/configs/security");
  private static final Path CATALOGUE =
      ROOT.resolve("docs/contrats/errors/catalogue-codes-erreur.md");

  @Test
  void everyErrorCodeMustBeDocumentedInCatalogue() throws IOException {
    String doc = Files.readString(CATALOGUE);
    for (ErrorCode code : ErrorCode.values()) {
      assertThat(doc)
          .as("Code %s absent du catalogue erreurs", code.name())
          .contains("`" + code.name() + "`");
    }
    // Sens inverse : seuls les codes de la table (`| `CODE` |`) doivent être implémentés.
    Matcher m = Pattern.compile("(?m)^\\| `([A-Z][A-Z_]+)` \\|").matcher(doc);
    Set<String> documented = new HashSet<>();
    while (m.find()) {
      documented.add(m.group(1));
    }
    Set<String> implemented = new HashSet<>();
    for (ErrorCode code : ErrorCode.values()) {
      implemented.add(code.name());
    }
    documented.removeAll(implemented);
    assertThat(documented).as("Codes documentés sans implémentation").isEmpty();
  }

  @Test
  void allErrorEntryPointsMustNegotiateRfc9457() throws IOException {
    String handler = Files.readString(EXCEPTION_DIR.resolve("GlobalExceptionHandler.java"));
    assertThat(handler)
        .as("GlobalExceptionHandler doit négocier problem+json")
        .contains("ProblemDetails.acceptsProblemJson")
        .contains("APPLICATION_PROBLEM_JSON");

    String entryPoint = Files.readString(SECURITY_DIR.resolve("RestAuthenticationEntryPoint.java"));
    assertThat(entryPoint)
        .as("401 doit négocier problem+json")
        .contains("ProblemDetails.acceptsProblemJson")
        .contains("APPLICATION_PROBLEM_JSON_VALUE")
        .as("401 doit émettre le challenge Bearer")
        .contains("WWW-Authenticate");

    String denied = Files.readString(SECURITY_DIR.resolve("RestAccessDeniedHandler.java"));
    assertThat(denied)
        .as("403 doit négocier problem+json")
        .contains("ProblemDetails.acceptsProblemJson")
        .contains("APPLICATION_PROBLEM_JSON_VALUE");
  }

  @Test
  void internalErrorMustNeverLeakExceptionMessage() throws IOException {
    String handler = Files.readString(EXCEPTION_DIR.resolve("GlobalExceptionHandler.java"));
    // Le handler 500 ne doit jamais propager le message de l'exception brute.
    Matcher unexpected =
        Pattern.compile("handleUnexpected\\(.*?\\n  \\}", Pattern.DOTALL).matcher(handler);
    assertThat(unexpected.find()).as("handleUnexpected introuvable").isTrue();
    String body = unexpected.group();
    assertThat(body).doesNotContain("ex.getMessage()");
    assertThat(body).contains("ErrorCode.INTERNAL_ERROR.getDefaultMessage()");
  }

  @Test
  void outboundDependencyErrorsMustBeNormalized() throws IOException {
    Path policies =
        ROOT.resolve(
            "src/main/java/fr/ece/identity_service/configs/web/OutboundFailurePolicies.java");
    String source = Files.readString(policies);
    assertThat(source)
        .as("Les erreurs sortantes doivent mapper vers DEPENDENCY_UNAVAILABLE")
        .contains("ErrorCode.DEPENDENCY_UNAVAILABLE");
    // Le message de l'exception distante ne doit pas être propagé tel quel.
    assertThat(source).doesNotContain("ex.getMessage()");
  }
}
