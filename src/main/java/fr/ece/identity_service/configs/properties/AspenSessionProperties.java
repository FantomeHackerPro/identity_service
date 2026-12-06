package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés externalisées du module {@code session} (`DEC-SES-01`, `DEC-SES-02`, rétention `P90D`
 * et réconciliation 60 min).
 */
@ConfigurationProperties(prefix = "aspen.session")
public record AspenSessionProperties(
    Duration historyRetention,
    Duration reconciliationInterval,
    Duration eventPollingInterval,
    boolean schedulingEnabled,
    boolean exposeIpToOwner) {

  public AspenSessionProperties {
    historyRetention =
        historyRetention != null && !historyRetention.isNegative() && !historyRetention.isZero()
            ? historyRetention
            : Duration.ofDays(90);
    reconciliationInterval =
        reconciliationInterval != null
                && !reconciliationInterval.isNegative()
                && !reconciliationInterval.isZero()
            ? reconciliationInterval
            : Duration.ofMinutes(60);
    eventPollingInterval =
        eventPollingInterval != null
                && !eventPollingInterval.isNegative()
                && !eventPollingInterval.isZero()
            ? eventPollingInterval
            : Duration.ofMinutes(1);
  }
}
