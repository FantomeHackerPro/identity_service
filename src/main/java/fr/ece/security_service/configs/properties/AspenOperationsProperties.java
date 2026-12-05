package fr.ece.security_service.configs.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés de politique de reprise bornée des opérations interservices. */
@ConfigurationProperties(prefix = "aspen.operations")
public record AspenOperationsProperties(RetryProperties retry) {

  public AspenOperationsProperties {
    retry = retry != null ? retry : new RetryProperties(3, 1000L, 2.0d);
  }

  public record RetryProperties(int maxAttempts, long initialInterval, double multiplier) {
    public RetryProperties {
      maxAttempts = maxAttempts > 0 ? maxAttempts : 3;
      initialInterval = initialInterval > 0 ? initialInterval : 1000L;
      multiplier = multiplier >= 1.0d ? multiplier : 2.0d;
    }
  }
}
