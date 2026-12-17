package fr.ece.identity_service.configs.security;

import java.time.Duration;

/**
 * Niveau de criticité d'une opération sensible ({@code ASP-ID-INC-13-002}, {@code
 * RG-ID-INC-13-001/006}).
 *
 * <p>La fraîcheur maximale d'authentification exigée est portée par le niveau lui-même ({@code
 * RG-ID-INC-13-008..010}) : {@code MEDIUM} ≤ 30 min, {@code HIGH} ≤ 5 min, {@code CRITICAL} ≤ 2 min
 * et exigences renforcées.
 */
public enum SensitiveOperationCriticality {
  /** Fraîcheur maximale {@value #MEDIUM_MAX_FRESHNESS_MINUTES} minutes. */
  MEDIUM(Duration.ofMinutes(30)),
  /** Fraîcheur maximale {@value #HIGH_MAX_FRESHNESS_MINUTES} minutes. */
  HIGH(Duration.ofMinutes(5)),
  /** Fraîcheur maximale {@value #CRITICAL_MAX_FRESHNESS_MINUTES} minutes, exigences renforcées. */
  CRITICAL(Duration.ofMinutes(2));

  static final int MEDIUM_MAX_FRESHNESS_MINUTES = 30;
  static final int HIGH_MAX_FRESHNESS_MINUTES = 5;
  static final int CRITICAL_MAX_FRESHNESS_MINUTES = 2;

  private final Duration maxAuthFreshness;

  SensitiveOperationCriticality(Duration maxAuthFreshness) {
    this.maxAuthFreshness = maxAuthFreshness;
  }

  /** Fraîcheur d'authentification maximale tolérée pour ce niveau ({@code auth_time}). */
  public Duration maxAuthFreshness() {
    return maxAuthFreshness;
  }
}
