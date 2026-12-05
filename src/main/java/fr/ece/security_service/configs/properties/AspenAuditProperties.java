package fr.ece.security_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés de rétention et d'activation de l'audit (`DEC-OPEN-06`). */
@ConfigurationProperties(prefix = "aspen.audit")
public record AspenAuditProperties(boolean enabled, Duration retention) {

  public AspenAuditProperties {
    retention = retention != null && !retention.isNegative() ? retention : Duration.ofDays(1095);
  }
}
