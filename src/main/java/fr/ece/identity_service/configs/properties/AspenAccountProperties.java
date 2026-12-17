package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés métier du cycle de vie des comptes. */
@ConfigurationProperties(prefix = "aspen.account")
public record AspenAccountProperties(
    String defaultStatus,
    boolean emailVerificationRequired,
    Duration deletionGracePeriod,
    Duration activationLinkValidity,
    Duration activationResendCooldown,
    Duration emailChangeValidity) {

  public AspenAccountProperties {
    defaultStatus =
        defaultStatus != null && !defaultStatus.isBlank() ? defaultStatus : "PENDING_VERIFICATION";
    deletionGracePeriod =
        deletionGracePeriod != null && !deletionGracePeriod.isNegative()
            ? deletionGracePeriod
            : Duration.ofDays(30);
    activationLinkValidity =
        activationLinkValidity != null
                && !activationLinkValidity.isNegative()
                && !activationLinkValidity.isZero()
            ? activationLinkValidity
            : Duration.ofHours(12);
    activationResendCooldown =
        activationResendCooldown != null && !activationResendCooldown.isNegative()
            ? activationResendCooldown
            : Duration.ofMinutes(5);
    emailChangeValidity =
        emailChangeValidity != null
                && !emailChangeValidity.isNegative()
                && !emailChangeValidity.isZero()
            ? emailChangeValidity
            : Duration.ofHours(12);
  }
}
