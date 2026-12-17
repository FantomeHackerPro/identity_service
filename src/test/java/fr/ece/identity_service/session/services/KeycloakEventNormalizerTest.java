package fr.ece.identity_service.session.services;

import static org.assertj.core.api.Assertions.assertThat;

import fr.ece.identity_service.keycloak.dtos.response.KeycloakUserEventRepresentation;
import fr.ece.identity_service.session.entities.SessionEventResult;
import fr.ece.identity_service.session.entities.SessionEventType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Tests unitaires du normaliseur d'événements Keycloak et du catalogue {@code
 * evenements-keycloak-v1.0} ({@code ASP-ID-INC-10-001/002}, {@code WP-ID-025}).
 */
class KeycloakEventNormalizerTest {

  private static final Instant FIXED_NOW = Instant.parse("2026-12-16T02:00:00Z");
  private static final KeycloakEventNormalizer NORMALIZER =
      new KeycloakEventNormalizer(Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

  @Test
  void shouldMapEveryCatalogueTypeToItsSessionEventType() {
    for (Map.Entry<String, SessionEventType> entry :
        KeycloakEventCatalogue.KEYCLOAK_TYPE_TO_SESSION_EVENT_TYPE.entrySet()) {
      KeycloakEventNormalizer.NormalizedEvent normalized =
          NORMALIZER.normalize(event(entry.getKey()));

      assertThat(normalized).as("type %s", entry.getKey()).isNotNull();
      assertThat(normalized.type()).isEqualTo(entry.getValue());
      assertThat(normalized.rawType()).isEqualTo(entry.getKey());
    }
    assertThat(KeycloakEventCatalogue.KEYCLOAK_TYPE_TO_SESSION_EVENT_TYPE).hasSize(9);
  }

  @Test
  void shouldMapCredentialEventsToCredentialUpdated() {
    // INC-14-017 (WP-ID-040) : UPDATE_PASSWORD / UPDATE_CREDENTIAL → CREDENTIAL_UPDATED,
    // déclencheur de la révocation de toutes les sessions ACTIVE (DEC-IMPL-45).
    assertThat(NORMALIZER.normalize(event("UPDATE_PASSWORD")).type())
        .isEqualTo(SessionEventType.CREDENTIAL_UPDATED);
    assertThat(NORMALIZER.normalize(event("update_credential")).type())
        .isEqualTo(SessionEventType.CREDENTIAL_UPDATED);
    assertThat(KeycloakEventCatalogue.isConsumed("UPDATE_PASSWORD")).isTrue();
  }

  @Test
  void shouldBeCaseAndWhitespaceInsensitiveForConsumedTypes() {
    assertThat(NORMALIZER.normalize(event("  login_error ")).type())
        .isEqualTo(SessionEventType.LOGIN);
    assertThat(KeycloakEventCatalogue.isConsumed("Remove_Session")).isTrue();
    assertThat(KeycloakEventCatalogue.isConsumed("UNKNOWN_TYPE")).isFalse();
    assertThat(KeycloakEventCatalogue.isConsumed(null)).isFalse();
    assertThat(KeycloakEventCatalogue.isConsumed("  ")).isFalse();
  }

  @Test
  void shouldRejectNullUnknownAndIncompleteEvents() {
    assertThat(NORMALIZER.normalize(null)).isNull();
    assertThat(NORMALIZER.normalize(event(null))).isNull();
    assertThat(NORMALIZER.normalize(event("   "))).isNull();
    assertThat(NORMALIZER.normalize(event("REGISTER"))).isNull();
    assertThat(NORMALIZER.normalize(eventWithUser("LOGIN", null))).isNull();
    assertThat(NORMALIZER.normalize(eventWithUser("LOGIN", "  "))).isNull();
  }

  @Test
  void shouldPreferKeycloakIdThenDeterministicCanonicalHash() {
    KeycloakEventNormalizer.NormalizedEvent withId =
        NORMALIZER.normalize(
            new KeycloakUserEventRepresentation(
                "evt-42",
                1_700_000_000_000L,
                "LOGIN",
                "realm",
                "client",
                "kc-sub",
                "sess-1",
                "10.0.0.1",
                null,
                null));
    assertThat(withId.externalEventId()).isEqualTo("evt-42");

    KeycloakUserEventRepresentation noId =
        new KeycloakUserEventRepresentation(
            null,
            1_700_000_000_000L,
            "LOGIN",
            "realm",
            "client",
            "kc-sub",
            "sess-1",
            "10.0.0.1",
            null,
            null);
    KeycloakEventNormalizer.NormalizedEvent first = NORMALIZER.normalize(noId);
    KeycloakEventNormalizer.NormalizedEvent second = NORMALIZER.normalize(noId);

    assertThat(first.externalEventId()).startsWith("hash:").hasSize(5 + 64);
    assertThat(first.externalEventId()).isEqualTo(second.externalEventId());

    KeycloakUserEventRepresentation different =
        new KeycloakUserEventRepresentation(
            " ",
            1_700_000_000_001L,
            "LOGIN",
            "realm",
            "client",
            "kc-sub",
            "sess-1",
            "10.0.0.1",
            null,
            null);
    assertThat(NORMALIZER.normalize(different).externalEventId())
        .isNotEqualTo(first.externalEventId());
  }

  @Test
  void shouldDeriveOccurredAtResultUserAgentSessionAndMetadata() {
    KeycloakEventNormalizer.NormalizedEvent normalized =
        NORMALIZER.normalize(
            new KeycloakUserEventRepresentation(
                "evt-7",
                1_767_225_600_000L,
                "LOGIN",
                "realm",
                "client-1",
                "kc-sub",
                "sess-9",
                "192.168.1.10",
                "invalid_grant",
                Map.of("user_agent", "AspenApp/1.0")));

    assertThat(normalized.occurredAt()).isEqualTo(Instant.ofEpochMilli(1_767_225_600_000L));
    assertThat(normalized.result()).isEqualTo(SessionEventResult.FAILURE);
    assertThat(normalized.ipAddress()).isEqualTo("192.168.1.10");
    assertThat(normalized.userAgent()).isEqualTo("AspenApp/1.0");
    assertThat(normalized.sessionId()).isEqualTo("sess-9");
    assertThat(normalized.clientId()).isEqualTo("client-1");
    assertThat(normalized.metadata()).containsEntry("clientId", "client-1");
    assertThat(normalized.userId()).isEqualTo("kc-sub");
  }

  @Test
  void shouldFallbackOccurredAtToClockAndSuccessOnBlankError() {
    KeycloakEventNormalizer.NormalizedEvent normalized =
        NORMALIZER.normalize(
            new KeycloakUserEventRepresentation(
                "evt-8",
                null,
                "LOGOUT",
                "realm",
                null,
                "kc-sub",
                null,
                null,
                "  ",
                Map.of("user_agent", "  ")));

    assertThat(normalized.occurredAt()).isEqualTo(FIXED_NOW);
    assertThat(normalized.result()).isEqualTo(SessionEventResult.SUCCESS);
    assertThat(normalized.sessionId()).isNull();
    assertThat(normalized.userAgent()).isNull();
    assertThat(normalized.metadata()).isNull();
  }

  @Test
  void shouldTruncateOversizedFields() {
    String longId = "x".repeat(300);
    String longAgent = "a".repeat(600);
    KeycloakEventNormalizer.NormalizedEvent normalized =
        NORMALIZER.normalize(
            new KeycloakUserEventRepresentation(
                longId,
                1L,
                "LOGIN",
                "realm",
                "c",
                "u",
                "s",
                "ip",
                null,
                Map.of("user_agent", longAgent)));

    assertThat(normalized.externalEventId())
        .hasSize(KeycloakEventCatalogue.EXTERNAL_EVENT_ID_MAX_LENGTH);
    assertThat(normalized.userAgent()).hasSize(500);
  }

  @Test
  void shouldPublishVersionedContractDocument() throws Exception {
    Path doc = Path.of("docs", "contrats", "synchronisation", "catalogue-evenements-keycloak.md");
    assertThat(Files.exists(doc)).isTrue();
    String content = Files.readString(doc);
    assertThat(content).contains(KeycloakEventCatalogue.CATALOGUE_VERSION);
    assertThat(content).contains("evenements-keycloak-v1.2");
    assertThat(content).contains("TERMINATED");
  }

  private static KeycloakUserEventRepresentation event(String type) {
    return eventWithUser(type, "kc-sub");
  }

  private static KeycloakUserEventRepresentation eventWithUser(String type, String userId) {
    return new KeycloakUserEventRepresentation(
        "evt-1",
        1_700_000_000_000L,
        type,
        "realm",
        "client",
        userId,
        "sess-1",
        "10.0.0.1",
        null,
        null);
  }
}
