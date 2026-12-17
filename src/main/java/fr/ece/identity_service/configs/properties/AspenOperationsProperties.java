package fr.ece.identity_service.configs.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/** Propriétés de politique de reprise bornée des opérations interservices. */
@ConfigurationProperties(prefix = "aspen.operations")
public record AspenOperationsProperties(
    RetryProperties retry,
    ResilienceProperties resilience,
    WorkerProperties worker,
    RetentionProperties retention) {

  private static final Duration DEFAULT_CIRCUIT_OPEN_DURATION = Duration.ofSeconds(30);

  public AspenOperationsProperties(RetryProperties retry, ResilienceProperties resilience) {
    this(retry, resilience, null, null);
  }

  public AspenOperationsProperties(
      RetryProperties retry, ResilienceProperties resilience, WorkerProperties worker) {
    this(retry, resilience, worker, null);
  }

  @ConstructorBinding
  public AspenOperationsProperties {
    retry = retry != null ? retry : new RetryProperties(3, 1000L, 2.0d);
    resilience =
        resilience != null
            ? resilience
            : new ResilienceProperties(true, 16, 3, DEFAULT_CIRCUIT_OPEN_DURATION);
    worker = worker != null ? worker : new WorkerProperties();
    retention = retention != null ? retention : new RetentionProperties();
  }

  public record RetryProperties(
      int maxAttempts, long initialInterval, double multiplier, double jitterRatio) {

    /** Ratio de jitter par défaut des reprises ({@code ASP-ID-INC-09-009}). */
    public static final double DEFAULT_JITTER_RATIO = 0.2;

    public RetryProperties(int maxAttempts, long initialInterval, double multiplier) {
      this(maxAttempts, initialInterval, multiplier, DEFAULT_JITTER_RATIO);
    }

    public RetryProperties {
      maxAttempts = maxAttempts > 0 ? maxAttempts : 3;
      initialInterval = initialInterval > 0 ? initialInterval : 1000L;
      multiplier = multiplier >= 1.0d ? multiplier : 2.0d;
      jitterRatio = jitterRatio >= 0.0d && jitterRatio <= 1.0d ? jitterRatio : DEFAULT_JITTER_RATIO;
    }
  }

  /**
   * Worker Outbox planifié ({@code ASP-ID-INC-09-006/007/008}, {@code WP-ID-029}) : fréquence de
   * passage, taille de lot bornée et lease au-delà de laquelle une opération {@code PROCESSING} est
   * considérée abandonnée et récupérée en {@code FAILED} rejouable.
   */
  public record WorkerProperties(
      boolean enabled, Duration fixedDelay, int batchSize, Duration staleProcessingTimeout) {

    public WorkerProperties() {
      this(true, Duration.ofSeconds(15), 20, Duration.ofMinutes(5));
    }

    public WorkerProperties {
      fixedDelay =
          fixedDelay != null && !fixedDelay.isNegative() && !fixedDelay.isZero()
              ? fixedDelay
              : Duration.ofSeconds(15);
      batchSize = batchSize > 0 ? Math.min(batchSize, 100) : 20;
      staleProcessingTimeout =
          staleProcessingTimeout != null
                  && !staleProcessingTimeout.isNegative()
                  && !staleProcessingTimeout.isZero()
              ? staleProcessingTimeout
              : Duration.ofMinutes(5);
    }
  }

  /**
   * Politique de conservation des opérations Outbox ({@code ASP-ID-INC-09-015}, {@code WP-ID-069})
   * : les opérations terminales ({@code COMPLETED}/{@code CANCELLED}) plus vieilles que {@code
   * completedRetention} sont purgées par lot ; {@code FAILED}/{@code PENDING}/ {@code PROCESSING}
   * sont conservées (file de reprise / admin).
   */
  public record RetentionProperties(Duration completedRetention, int purgeBatchSize) {

    public RetentionProperties() {
      this(Duration.ofDays(180), 500);
    }

    public RetentionProperties {
      completedRetention =
          completedRetention != null
                  && !completedRetention.isNegative()
                  && !completedRetention.isZero()
              ? completedRetention
              : Duration.ofDays(180);
      purgeBatchSize = purgeBatchSize > 0 ? Math.min(purgeBatchSize, 5000) : 500;
    }
  }

  /**
   * Résilience mutualisée des appels sortants : bulkhead d'isolation, circuit breaker fail closed
   * et activation par profil ({@code ASP-ID-INC-06-007..010}).
   */
  public record ResilienceProperties(
      boolean enabled, int maxConcurrentCalls, int failureThreshold, Duration openDuration) {

    public ResilienceProperties {
      maxConcurrentCalls = maxConcurrentCalls > 0 ? maxConcurrentCalls : 16;
      failureThreshold = failureThreshold > 0 ? failureThreshold : 3;
      openDuration =
          openDuration != null && !openDuration.isNegative() && !openDuration.isZero()
              ? openDuration
              : DEFAULT_CIRCUIT_OPEN_DURATION;
    }
  }
}
