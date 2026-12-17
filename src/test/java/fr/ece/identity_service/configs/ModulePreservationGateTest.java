package fr.ece.identity_service.configs;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.security.EndpointSecurityCatalog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Quality gate de préservation des modules et données existants ({@code WP-ID-020}, {@code
 * NR-ID-001..060} / {@code CA-NR-*}, {@code P0}) : les modules {@code professional}, {@code
 * preferences}, {@code storage} et {@code directory} conservent leurs endpoints classifiés, les
 * migrations historiques {@code V1..V11} sont présentes et aucun artefact interdit ({@code
 * AGENTS.md §2}) n'a été introduit.
 */
class ModulePreservationGateTest {

  private static final Path MAIN_JAVA = Path.of("src/main/java");
  private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");
  private static final Path POM = Path.of("pom.xml");
  private static final List<String> PRESERVED_MODULES =
      List.of("professional", "preferences", "storage", "directory");

  /** Artefacts explicitement interdits par {@code AGENTS.md §2} / {@code DEV-AI-05/12}. */
  private static final List<String> FORBIDDEN_SOURCE_PATTERNS =
      List.of(
          "io.jsonwebtoken",
          "jjwt",
          "org.springframework.security.crypto.bcrypt",
          "BCryptPasswordEncoder",
          "UserDetailsService",
          "org.springframework.data.redis",
          "spring.kafka",
          "org.springframework.amqp",
          "RequestMapping(\"/api/auth",
          "RequestMapping(\"/api/auth/");

  private static final List<String> FORBIDDEN_DEPENDENCIES =
      List.of("jjwt", "spring-boot-starter-data-redis", "spring-kafka", "spring-rabbitmq");

  @Test
  void preservedModulesMustKeepTheirRestControllersAndEntities() throws IOException {
    for (String module : PRESERVED_MODULES) {
      Path moduleDir = MAIN_JAVA.resolve("fr/ece/identity_service").resolve(module);
      assertThat(moduleDir).as("module dir %s", module).exists();

      List<Path> controllers =
          Files.walk(moduleDir)
              .filter(p -> p.getFileName().toString().endsWith("RestController.java"))
              .toList();
      assertThat(controllers).as("%s must expose at least one RestController", module).isNotEmpty();

      // I11 : directory ne possède aucune table par défaut (composition via services) ;
      // les autres modules préservés doivent conserver leurs entités.
      Path entitiesDir = moduleDir.resolve("entities");
      if (Files.isDirectory(entitiesDir)) {
        List<Path> entities =
            Files.walk(entitiesDir)
                .filter(p -> p.getFileName().toString().endsWith(".java"))
                .toList();
        assertThat(entities).as("%s must keep its persistence entities", module).isNotEmpty();
      } else {
        assertThat(module).as("only directory may lack entities").isEqualTo("directory");
        assertThat(moduleDir.resolve("services")).as("directory must keep its services").exists();
      }
    }
  }

  @Test
  void endpointCatalogMustStillCoverEveryPreservedModule() {
    Map<String, Long> endpointsByModule =
        EndpointSecurityCatalog.REST_ENDPOINTS.stream()
            .collect(
                Collectors.groupingBy(
                    EndpointSecurityCatalog.EndpointEntry::ownerModule, Collectors.counting()));

    for (String module : PRESERVED_MODULES) {
      assertThat(endpointsByModule.getOrDefault(module, 0L))
          .as("endpoint catalog must still classify %s endpoints", module)
          .isPositive();
    }
  }

  @Test
  void historicalMigrationsMustRemainPresent() throws IOException {
    // AGENTS.md §5 / NR-ID : V1..V9 jamais réécrites ; V10/V11 livrées en EXPAND_CONTRACT.
    // Toute migration ultérieure (V12+) ne doit pas faire disparaître les versions historiques.
    Set<String> files =
        Files.list(MIGRATIONS)
            .map(p -> p.getFileName().toString())
            .filter(n -> n.endsWith(".sql"))
            .collect(Collectors.toSet());

    for (int v = 1; v <= 11; v++) {
      String prefix = String.format("V%d__", v);
      assertThat(files.stream().filter(n -> n.startsWith(prefix)).count())
          .as("migration %s must exist exactly once", prefix)
          .isEqualTo(1);
    }
    assertThat(files.stream().filter(n -> n.startsWith("V0")).count())
        .as("no V0 migration allowed")
        .isZero();
  }

  @Test
  void forbiddenArtifactsMustNotExist() throws IOException {
    // 1. Aucun module/package interdit dans les sources.
    assertThat(MAIN_JAVA.resolve("fr/ece/identity_service/auth")).doesNotExist();

    // 2. Aucun pattern interdit dans le code source.
    List<Path> sources = Files.walk(MAIN_JAVA).filter(p -> p.toString().endsWith(".java")).toList();
    for (Path source : sources) {
      String content = Files.readString(source);
      for (String pattern : FORBIDDEN_SOURCE_PATTERNS) {
        assertThat(content)
            .as("%s must not contain forbidden pattern '%s'", source, pattern)
            .doesNotContain(pattern);
      }
      // Aucun champ mot de passe dans les entités persistées.
      if (source.toString().contains("entities")) {
        assertThat(content.toLowerCase()).doesNotContain("password");
      }
    }

    // 3. Aucune dépendance interdite dans pom.xml.
    String pom = Files.readString(POM);
    for (String dep : FORBIDDEN_DEPENDENCIES) {
      assertThat(pom).as("pom.xml must not declare %s", dep).doesNotContain(dep);
    }
  }
}
