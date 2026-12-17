package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Quality Gate conventions API ({@code ASP-ID-INC-18-014..018}, {@code WP-ID-059}) : {@code @Valid}
 * sur chaque {@code @RequestBody}, Bean Validation sur les DTO REST, anti mass-assignment, et
 * conventions documentées dans {@code docs/API_CONVENTIONS.md}.
 */
class ApiConventionsGateTest {

  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final Path MAIN = ROOT.resolve("src/main/java/fr/ece/identity_service");
  private static final Path DOC = ROOT.resolve("docs/API_CONVENTIONS.md");

  /** DTO REST tout-optionnel (PATCH) : enums auto-validés, absence = inchangé. */
  private static final Set<String> VALIDATION_EXEMPTIONS = Set.of("UserLanguageUpdateRequest");

  /** Champs techniques interdits en entrée (anti mass-assignment, INC-18-016). */
  private static final Set<String> FORBIDDEN_COMPONENTS =
      Set.of(
          "keycloakUserId",
          "keycloakId",
          "password",
          "passwd",
          "secret",
          "token",
          "accessToken",
          "refreshToken",
          "roles",
          "authorities",
          "accountStatus",
          "lifecycleStatus",
          "createdAt",
          "updatedAt");

  private static final Pattern REQUEST_BODY = Pattern.compile("@RequestBody");
  private static final Pattern VALID_REQUEST_BODY =
      Pattern.compile("@Valid\\s+@RequestBody|@RequestBody\\s+@Valid");
  private static final Pattern BODY_TYPE =
      Pattern.compile("@RequestBody\\s+(?:@\\w+(?:\\([^)]*\\))?\\s+)*(\\w+)\\s+\\w+");
  private static final Pattern RECORD_HEADER =
      Pattern.compile("record\\s+\\w+\\s*\\((.*?)\\)\\s*(?:\\{|implements)", Pattern.DOTALL);
  private static final Pattern COMPONENT_NAME =
      Pattern.compile("([\\w<>\\[\\],.?\\s]+?)\\s+(\\w+)\\s*[,)=]");

  @Test
  void everyRequestBodyMustBeValidated() throws IOException {
    for (Path controller : controllers()) {
      String source = Files.readString(controller);
      int bodies = count(REQUEST_BODY, source);
      int validated = count(VALID_REQUEST_BODY, source);
      assertThat(validated)
          .as("@RequestBody sans @Valid dans %s", controller.getFileName())
          .isEqualTo(bodies);
    }
  }

  @Test
  void everyRestRequestDtoMustCarryBeanValidation() throws IOException {
    Set<String> restTypes = new HashSet<>();
    for (Path controller : controllers()) {
      Matcher m = BODY_TYPE.matcher(Files.readString(controller));
      while (m.find()) {
        restTypes.add(m.group(1));
      }
    }
    assertThat(restTypes).as("Aucun DTO @RequestBody découvert").isNotEmpty();

    for (String type : restTypes) {
      if (VALIDATION_EXEMPTIONS.contains(type)) {
        continue;
      }
      Path dto = findDto(type);
      assertThat(dto).as("DTO REST introuvable : %s", type).isNotNull();
      String source = stripComments(Files.readString(dto));
      assertThat(source)
          .as("DTO REST %s sans annotation Bean Validation", type)
          .contains("jakarta.validation");
    }
  }

  @Test
  void requestDtosMustNotExposeTechnicalFields() throws IOException {
    try (Stream<Path> files =
        Files.walk(MAIN)
            .filter(
                p ->
                    p.toString().contains("dtos\\request")
                        || p.toString().contains("dtos/request"))) {
      for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
        String source = stripComments(Files.readString(file));
        Matcher m = RECORD_HEADER.matcher(source);
        if (!m.find()) {
          continue;
        }
        Set<String> components = new HashSet<>();
        Matcher cm = COMPONENT_NAME.matcher(m.group(1));
        while (cm.find()) {
          components.add(cm.group(2));
        }
        Set<String> forbidden = new java.util.HashSet<>(components);
        forbidden.retainAll(FORBIDDEN_COMPONENTS);
        assertThat(forbidden)
            .as("Champs techniques exposés en entrée : %s", file.getFileName())
            .isEmpty();
      }
    }
  }

  @Test
  void conventionsDocumentMustCoverAllSections() throws IOException {
    String doc = Files.readString(DOC);
    for (String section :
        List.of(
            "## 1. DTO et validation",
            "## 2. Types et formats JSON",
            "## 3. Pagination, tri, filtres",
            "## 4. Sémantiques de modification",
            "## 5. Erreurs",
            "MAX_PAGE_SIZE",
            "PageResponse",
            "PATCH",
            "PUT",
            "ISO-8601",
            "mass-assignment")) {
      assertThat(doc)
          .as("Section manquante dans API_CONVENTIONS.md : %s", section)
          .contains(section);
    }
  }

  private static List<Path> controllers() throws IOException {
    try (Stream<Path> files = Files.walk(MAIN)) {
      return files.filter(p -> p.getFileName().toString().endsWith("RestController.java")).toList();
    }
  }

  private static int count(Pattern pattern, String source) {
    int n = 0;
    Matcher m = pattern.matcher(source);
    while (m.find()) {
      n++;
    }
    return n;
  }

  private static Path findDto(String type) throws IOException {
    try (Stream<Path> files = Files.walk(MAIN)) {
      return files
          .filter(p -> p.getFileName().toString().equals(type + ".java"))
          .findFirst()
          .orElse(null);
    }
  }

  /** Supprime commentaires et javadoc pour n'analyser que le code. */
  private static String stripComments(String source) {
    return source.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)//.*$", "");
  }
}
