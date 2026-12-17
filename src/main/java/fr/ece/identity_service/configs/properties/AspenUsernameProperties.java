package fr.ece.identity_service.configs.properties;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés du username indépendant de l'email ({@code ASP-ID-INC-07-003..006}). Toutes les
 * valeurs sont externalisées avec une hypothèse par défaut explicite (voir {@code
 * docs/implementation/OPEN_DECISIONS.md}).
 */
@ConfigurationProperties(prefix = "aspen.identity.username")
public record AspenUsernameProperties(
    List<String> reserved, int minLength, int maxLength, String pattern, int maxCollisionAttempts) {

  private static final List<String> DEFAULT_RESERVED =
      List.of(
          "admin",
          "administrator",
          "root",
          "system",
          "systeme",
          "support",
          "aspen",
          "keycloak",
          "security",
          "api",
          "identity",
          "service",
          "help",
          "helpdesk",
          "moderator",
          "owner",
          "guest",
          "postmaster",
          "webmaster",
          "noreply",
          "no-reply",
          "anonymous",
          "www");
  private static final int DEFAULT_MIN_LENGTH = 3;
  private static final int DEFAULT_MAX_LENGTH = 64;
  private static final String DEFAULT_PATTERN = "^[a-z0-9][a-z0-9._-]{2,63}$";
  private static final int DEFAULT_MAX_COLLISION_ATTEMPTS = 5;

  public AspenUsernameProperties {
    reserved =
        reserved == null || reserved.isEmpty()
            ? DEFAULT_RESERVED
            : reserved.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(value -> value.strip().toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
    minLength = minLength > 0 ? minLength : DEFAULT_MIN_LENGTH;
    maxLength = maxLength >= minLength ? maxLength : DEFAULT_MAX_LENGTH;
    pattern = pattern != null && !pattern.isBlank() ? pattern : DEFAULT_PATTERN;
    maxCollisionAttempts =
        maxCollisionAttempts >= 0 ? maxCollisionAttempts : DEFAULT_MAX_COLLISION_ATTEMPTS;
    // Échec rapide au démarrage si le motif externalisé est invalide (fail closed).
    Pattern.compile(pattern);
  }

  /** Motif compilé du format de username normalisé. */
  public Pattern compiledPattern() {
    return Pattern.compile(pattern);
  }

  /** Indique si le username normalisé appartient au catalogue des noms réservés. */
  public boolean isReserved(String normalizedUsername) {
    return reserved.contains(normalizedUsername);
  }
}
