package fr.ece.identity_service.configs.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Quality Gate supply chain ({@code ASP-ID-INC-20-019..024}, {@code WP-ID-075}) : SBOM CycloneDX et
 * traçabilité d'artefact câblés dans le build, scan OWASP dependency-check disponible via le profil
 * {@code supply-chain}, suppressions et registre d'exceptions gouvernés.
 */
class SupplyChainGateTest {

  private static final Path PROJECT_ROOT = Path.of("").toAbsolutePath();
  private static final Path POM = PROJECT_ROOT.resolve("pom.xml");
  private static final Path SUPPRESSIONS =
      PROJECT_ROOT.resolve("dependency-check-suppressions.xml");
  private static final Path DEPENDABOT = PROJECT_ROOT.resolve(".github/dependabot.yml");
  private static final Path EXCEPTIONS_DOC =
      PROJECT_ROOT.resolve("docs/VULNERABILITY_EXCEPTIONS.md");

  @Test
  void pomMustGenerateSbomAndEmbedBuildTraceability() throws Exception {
    Document pom = parse(POM);

    List<String> artifactIds = new ArrayList<>();
    for (Element plugin : elements(pom.getDocumentElement(), "plugin")) {
      artifactIds.add(childText(plugin, "artifactId"));
    }

    assertThat(artifactIds)
        .as("CycloneDX SBOM plugin (INC-20-022) and build traceability plugins (INC-20-024)")
        .contains(
            "cyclonedx-maven-plugin", "git-commit-id-maven-plugin", "spring-boot-maven-plugin");

    Element cyclonedx = pluginByArtifactId(pom.getDocumentElement(), "cyclonedx-maven-plugin");
    assertThat(goalTexts(cyclonedx)).contains("makeAggregateBom");

    Element gitCommitId =
        pluginByArtifactId(pom.getDocumentElement(), "git-commit-id-maven-plugin");
    assertThat(goalTexts(gitCommitId)).contains("revision");
    assertThat(childText(gitCommitId, "generateGitPropertiesFile")).isEqualTo("true");
  }

  @Test
  void pomMustExposeOwaspDependencyCheckUnderSupplyChainProfile() throws Exception {
    Document pom = parse(POM);
    Element profile = firstDescendant(pom.getDocumentElement(), "profile", "supply-chain");

    assertThat(profile)
        .as("OWASP dependency-check must be available via -Psupply-chain (INC-20-019/020)")
        .isNotNull();
    Element dependencyCheck = pluginByArtifactId(profile, "dependency-check-maven");
    assertThat(dependencyCheck).isNotNull();
    assertThat(goalTexts(dependencyCheck)).contains("check");
    assertThat(childText(dependencyCheck, "failBuildOnCVSS")).isNotBlank();
    assertThat(childText(dependencyCheck, "suppressionFiles"))
        .contains("dependency-check-suppressions.xml");
  }

  @Test
  void dependabotMustCoverMavenAndGithubActions() throws IOException {
    assertThat(DEPENDABOT).exists();
    String content = Files.readString(DEPENDABOT);
    assertThat(content)
        .contains("package-ecosystem: maven")
        .contains("package-ecosystem: github-actions");
  }

  @Test
  void everyDependencyCheckSuppressionMustCarryGovernedNotes() throws Exception {
    assertThat(SUPPRESSIONS).exists();
    Document suppressions = parse(SUPPRESSIONS);

    for (Element suppress : elements(suppressions.getDocumentElement(), "suppress")) {
      String notes = childText(suppress, "notes");
      assertThat(notes)
          .as(
              "Each suppression must document justification + expiry per"
                  + " docs/VULNERABILITY_EXCEPTIONS.md (INC-20-023)")
          .isNotBlank()
          .containsPattern("\\d{4}-\\d{2}-\\d{2}");
    }
  }

  @Test
  void exceptionsRegisterMustExistAndDefineGovernanceRules() throws IOException {
    assertThat(EXCEPTIONS_DOC).exists();
    String content = Files.readString(EXCEPTIONS_DOC);
    assertThat(content)
        .contains("INC-20-023")
        .contains("EXPIRY")
        .contains("revue trimestrielle")
        .contains("dependency-check-suppressions.xml");
  }

  private static Document parse(Path file) throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    return factory.newDocumentBuilder().parse(file.toFile());
  }

  private static List<Element> elements(Element root, String tag) {
    List<Element> result = new ArrayList<>();
    NodeList nodes = root.getElementsByTagName(tag);
    for (int i = 0; i < nodes.getLength(); i++) {
      result.add((Element) nodes.item(i));
    }
    return result;
  }

  private static Element firstDescendant(Element root, String tag, String idText) {
    for (Element el : elements(root, tag)) {
      if (idText.equals(childText(el, "id"))) {
        return el;
      }
    }
    return null;
  }

  private static Element pluginByArtifactId(Element scope, String artifactId) {
    for (Element plugin : elements(scope, "plugin")) {
      if (artifactId.equals(childText(plugin, "artifactId"))) {
        return plugin;
      }
    }
    return null;
  }

  private static List<String> goalTexts(Element plugin) {
    List<String> goals = new ArrayList<>();
    for (Element goal : elements(plugin, "goal")) {
      goals.add(goal.getTextContent().trim());
    }
    return goals;
  }

  private static String childText(Element parent, String tag) {
    NodeList nodes = parent.getElementsByTagName(tag);
    if (nodes.getLength() == 0) {
      return "";
    }
    Node node = nodes.item(0);
    return node.getTextContent().trim();
  }
}
