package fr.ece.security_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés métier du cycle de vie des comptes (`DEC-OPEN-06`). */
@ConfigurationProperties(prefix = "aspen.account")
public record AspenAccountProperties(
    String defaultStatus, boolean emailVerificationRequired, Duration deletionGracePeriod) {

  public AspenAccountProperties {
    defaultStatus =
        defaultStatus != null && !defaultStatus.isBlank() ? defaultStatus : "PENDING_VERIFICATION";
    deletionGracePeriod =
        deletionGracePeriod != null && !deletionGracePeriod.isNegative()
            ? deletionGracePeriod
            : Duration.ofDays(30);
  }
}
