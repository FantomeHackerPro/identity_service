package fr.ece.identity_service.session.services;

import fr.ece.identity_service.session.entities.SessionEventType;
import java.util.Locale;
import java.util.Map;

/**
 * Catalogue machine-readable des événements Keycloak consommés par ASPEN ({@code
 * ASP-ID-INC-10-001/002}, {@code WP-ID-025}) — source de vérité du mapping {@code type brut
 * Keycloak → SessionEventType} et des bornes de normalisation. Version du contrat : {@code
 * evenements-keycloak-v1.2} (voir {@code
 * docs/contrats/synchronisation/catalogue-evenements-keycloak.md}).
 */
public final class KeycloakEventCatalogue {

  /** Version du contrat événementiel normalisé. */
  public static final String CATALOGUE_VERSION = "evenements-keycloak-v1.2";

  /** Longueur max conservée pour le type brut Keycloak dans {@code inbox_event.event_type}. */
  public static final int RAW_TYPE_MAX_LENGTH = 60;

  /** Longueur max de la clé de déduplication externe ({@code session_event.external_event_id}). */
  public static final int EXTERNAL_EVENT_ID_MAX_LENGTH = 200;

  /**
   * Types d'événements Keycloak Admin {@code /events} consommés par ASPEN et leur type applicatif
   * normalisé. Tout type absent de cette table est ignoré à l'ingestion.
   */
  public static final Map<String, SessionEventType> KEYCLOAK_TYPE_TO_SESSION_EVENT_TYPE =
      Map.ofEntries(
          Map.entry("LOGIN", SessionEventType.LOGIN),
          Map.entry("LOGIN_ERROR", SessionEventType.LOGIN),
          Map.entry("LOGOUT", SessionEventType.LOGOUT),
          Map.entry("LOGOUT_ERROR", SessionEventType.LOGOUT),
          Map.entry("USER_SESSION_CREATE", SessionEventType.SESSION_CREATED),
          Map.entry("USER_SESSION_DELETE", SessionEventType.SESSION_REVOKED),
          Map.entry("REMOVE_SESSION", SessionEventType.SESSION_REVOKED),
          // INC-14-017 (WP-ID-040) : changement/réinitialisation de credential → révocation de
          // toutes les sessions ACTIVE de l'utilisateur (politique DEC-IMPL-45).
          Map.entry("UPDATE_PASSWORD", SessionEventType.CREDENTIAL_UPDATED),
          Map.entry("UPDATE_CREDENTIAL", SessionEventType.CREDENTIAL_UPDATED));

  private KeycloakEventCatalogue() {}

  /** Vrai si le type brut Keycloak (insensible à la casse/espaces) est consommé par ASPEN. */
  public static boolean isConsumed(String rawType) {
    if (rawType == null || rawType.isBlank()) {
      return false;
    }
    return KEYCLOAK_TYPE_TO_SESSION_EVENT_TYPE.containsKey(
        rawType.strip().toUpperCase(Locale.ROOT));
  }
}
