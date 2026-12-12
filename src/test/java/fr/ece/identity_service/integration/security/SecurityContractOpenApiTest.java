package fr.ece.identity_service.integration.security;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.configs.exception.ApiErrorResponse;
import fr.ece.identity_service.enums.Decision;
import fr.ece.identity_service.enums.ReasonCode;
import fr.ece.identity_service.enums.ScopeType;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.identity_service.integration.security.dtos.response.AuthorizationDecisionResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Test de contrat contre l'OpenAPI réel du Security Service (SEC-INT-F-012 ; `DEC-INT-SEC-05`,
 * OPEN-10), versionné dans {@code docs/contrats/security-service-openapi.json}.
 *
 * <p>Garantit que les DTO consommés par Identity Service restent conformes au schéma publié :
 * chemin et verbe de l'endpoint de décision, propriétés sérialisées (aucun champ ajouté, renommé ou
 * supprimé), champs requis, longueurs maximales, valeurs d'énumération et enveloppe d'erreur. Toute
 * dérive du contrat fait échouer ce test.
 */
class SecurityContractOpenApiTest {

  private static final String SPEC_FILE = "security-service-openapi.json";
  private static final String DECISIONS_PATH = "/api/v1/authorization/decisions";

  private static JsonNode root;
  private static JsonNode schemas;

  @BeforeAll
  static void loadSpecification() throws Exception {
    Path spec = Path.of(System.getProperty("user.dir"), "docs", "contrats", SPEC_FILE);
    assertThat(Files.exists(spec)).as("OpenAPI Security Service versionné : %s", spec).isTrue();
    root = new ObjectMapper().readTree(spec.toFile());
    schemas = root.at("/components/schemas");
  }

  @Test
  void decisionEndpointAndSchemasAreDeclared() {
    JsonNode post = root.at("/paths").path(DECISIONS_PATH).path("post");
    assertThat(post.isMissingNode()).isFalse();
    assertThat(
            post.path("requestBody")
                .path("content")
                .path("application/json")
                .path("schema")
                .path("$ref")
                .asText())
        .isEqualTo("#/components/schemas/AuthorizationDecisionRequest");
    assertThat(
            post.path("responses")
                .path("200")
                .path("content")
                .path("*/*")
                .path("schema")
                .path("$ref")
                .asText())
        .isEqualTo("#/components/schemas/AuthorizationDecisionResponse");
  }

  @Test
  void decisionRequestMatchesSchema() {
    JsonNode schema = schemas.path("AuthorizationDecisionRequest");
    assertThat(propertyNames(schema))
        .containsExactlyInAnyOrderElementsOf(
            recordPropertyNames(AuthorizationDecisionRequest.class));
    assertThat(requiredByDto(AuthorizationDecisionRequest.class))
        .containsExactlyInAnyOrderElementsOf(stringValues(schema.path("required")));
    assertThat(stringValues(schema.path("required")))
        .containsExactlyInAnyOrder("action", "actorId");
    assertSizeConstraintsWithinSchema(AuthorizationDecisionRequest.class, schema);
  }

  @Test
  void decisionResponseMatchesSchema() {
    JsonNode schema = schemas.path("AuthorizationDecisionResponse");
    assertThat(propertyNames(schema))
        .containsExactlyInAnyOrderElementsOf(
            recordPropertyNames(AuthorizationDecisionResponse.class));
  }

  @Test
  void scopeTypeEnumMatchesSchema() {
    JsonNode scopeType =
        schemas.path("AuthorizationDecisionRequest").path("properties").path("scopeType");
    assertThat(enumValues(scopeType))
        .containsExactlyInAnyOrderElementsOf(enumNames(ScopeType.class));
  }

  @Test
  void decisionEnumMatchesSchema() {
    JsonNode decision =
        schemas.path("AuthorizationDecisionResponse").path("properties").path("decision");
    assertThat(enumValues(decision)).containsExactlyInAnyOrderElementsOf(enumNames(Decision.class));
  }

  @Test
  void reasonCodesAreDocumentedInSchema() {
    String description =
        schemas
            .path("AuthorizationDecisionResponse")
            .path("properties")
            .path("reasonCode")
            .path("description")
            .asText();
    for (ReasonCode reasonCode : ReasonCode.values()) {
      assertThat(description).contains(reasonCode.name());
    }
  }

  @Test
  void errorEnvelopeMatchesSchema() {
    JsonNode schema = schemas.path("ApiErrorResponse");
    assertThat(propertyNames(schema))
        .containsExactlyInAnyOrderElementsOf(recordPropertyNames(ApiErrorResponse.class));
  }

  private static void assertSizeConstraintsWithinSchema(Class<?> recordType, JsonNode schema) {
    for (RecordComponent component : recordType.getRecordComponents()) {
      JsonNode property = schema.path("properties").path(component.getName());
      assertThat(property.isMissingNode())
          .as("Propriété %s déclarée", component.getName())
          .isFalse();
      Size size = component.getAccessor().getAnnotation(Size.class);
      if (size != null && property.has("maxLength")) {
        assertThat(size.max())
            .as("maxLength de %s ≤ schéma", component.getName())
            .isLessThanOrEqualTo(property.path("maxLength").asInt());
      }
    }
  }

  private static List<String> requiredByDto(Class<?> recordType) {
    return Arrays.stream(recordType.getRecordComponents())
        .filter(component -> component.getAccessor().getAnnotation(NotBlank.class) != null)
        .map(RecordComponent::getName)
        .toList();
  }

  private static List<String> recordPropertyNames(Class<?> recordType) {
    return Arrays.stream(recordType.getRecordComponents()).map(RecordComponent::getName).toList();
  }

  private static List<String> propertyNames(JsonNode schema) {
    return schema.path("properties").properties().stream().map(Map.Entry::getKey).toList();
  }

  private static List<String> enumValues(JsonNode schema) {
    return stringValues(schema.path("enum"));
  }

  private static List<String> enumNames(Class<? extends Enum<?>> enumType) {
    return Arrays.stream(enumType.getEnumConstants()).map(Enum::name).toList();
  }

  private static List<String> stringValues(JsonNode arrayNode) {
    List<String> values = new ArrayList<>();
    arrayNode.forEach(node -> values.add(node.asText()));
    return values;
  }
}
