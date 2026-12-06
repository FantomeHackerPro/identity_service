package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés externalisées du module {@code directory} : bornes anti-abus sur les critères et
 * limitation de débit contre l'énumération d'emails (`DIR-007`, `DIR-010`).
 */
@ConfigurationProperties(prefix = "aspen.directory")
public record AspenDirectoryProperties(
    int minQueryLength,
    int maxQueryLength,
    int maxFilterValues,
    int emailSearchMaxAttempts,
    Duration emailSearchWindow) {

  public AspenDirectoryProperties {
    minQueryLength = minQueryLength > 0 ? minQueryLength : 3;
    maxQueryLength = maxQueryLength >= minQueryLength ? maxQueryLength : 100;
    maxFilterValues = maxFilterValues > 0 ? maxFilterValues : 20;
    emailSearchMaxAttempts = emailSearchMaxAttempts > 0 ? emailSearchMaxAttempts : 10;
    emailSearchWindow =
        emailSearchWindow != null && !emailSearchWindow.isNegative() && !emailSearchWindow.isZero()
            ? emailSearchWindow
            : Duration.ofMinutes(1);
  }
}
