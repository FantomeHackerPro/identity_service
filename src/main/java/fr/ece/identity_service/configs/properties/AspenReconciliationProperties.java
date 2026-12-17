package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés externalisées du moteur de réconciliation Identity ↔ Keycloak ({@code
 * ASP-ID-INC-11-001/002}, {@code LOT-ID-11}) : intervalles incrémental/complet, taille de lot
 * bornée et activation de l'ordonnancement.
 */
@ConfigurationProperties(prefix = "aspen.reconciliation")
public record AspenReconciliationProperties(
    Duration incrementalInterval,
    Duration fullInterval,
    Duration retention,
    Integer batchSize,
    boolean schedulingEnabled) {

  /** Plafond dur du nombre d'identités traitées par exécution. */
  public static final int MAX_BATCH_SIZE = 1000;

  public AspenReconciliationProperties {
    incrementalInterval =
        incrementalInterval != null
                && !incrementalInterval.isNegative()
                && !incrementalInterval.isZero()
            ? incrementalInterval
            : Duration.ofMinutes(15);
    fullInterval =
        fullInterval != null && !fullInterval.isNegative() && !fullInterval.isZero()
            ? fullInterval
            : Duration.ofDays(1);
    retention =
        retention != null && !retention.isNegative() && !retention.isZero()
            ? retention
            : Duration.ofDays(90);
    batchSize = batchSize != null && batchSize > 0 ? Math.min(batchSize, MAX_BATCH_SIZE) : 200;
  }
}
