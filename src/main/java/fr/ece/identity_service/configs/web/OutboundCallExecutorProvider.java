package fr.ece.identity_service.configs.web;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/**
 * Exécuteur mutualisé des appels sortants : retry borné sur erreurs transitoires, bulkhead par
 * dépendance, circuit breaker fail closed et métriques {@code aspen.outbound.calls}
 * (ASP-ID-INC-06-007..010).
 */
@Slf4j
public class OutboundCallExecutorProvider implements OutboundCallExecutor {

  private static final String METRIC_NAME = "aspen.outbound.calls";

  private final AspenOperationsProperties.RetryProperties retryProperties;
  private final AspenOperationsProperties.ResilienceProperties resilienceProperties;
  private final Clock clock;
  private final MeterRegistry meterRegistry;
  private final ConcurrentMap<String, DependencyGuard> guards = new ConcurrentHashMap<>();

  public OutboundCallExecutorProvider(
      AspenOperationsProperties operationsProperties, Clock clock, MeterRegistry meterRegistry) {
    Objects.requireNonNull(operationsProperties, "operationsProperties must not be null");
    this.retryProperties = operationsProperties.retry();
    this.resilienceProperties = operationsProperties.resilience();
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    this.meterRegistry = Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
  }

  @Override
  public <T> T execute(
      String dependency, String operation, Supplier<T> action, OutboundFailurePolicy policy) {
    Objects.requireNonNull(action, "action must not be null");
    Objects.requireNonNull(policy, "policy must not be null");
    String dependencyTag = tag(dependency, "outbound");
    String operationTag = tag(operation, "call");
    Timer.Sample sample = Timer.start(meterRegistry);
    String outcome = "error";
    DependencyGuard guard = resilienceProperties.enabled() ? guardFor(dependencyTag) : null;
    boolean permitAcquired = false;
    try {
      if (guard != null) {
        Admission admission = guard.admit(clock.instant());
        if (admission == Admission.CIRCUIT_OPEN) {
          outcome = "circuit_open";
          throw dependencyUnavailable("Outbound dependency circuit open: " + dependencyTag);
        }
        if (admission == Admission.SATURATED) {
          outcome = "saturated";
          throw dependencyUnavailable("Outbound dependency saturated: " + dependencyTag);
        }
        permitAcquired = true;
      }
      T result = executeWithRetry(dependencyTag, operationTag, action, policy);
      if (guard != null) {
        guard.onSuccess();
      }
      outcome = "success";
      return result;
    } catch (RuntimeException ex) {
      if (guard != null && permitAcquired && isCircuitFailure(ex)) {
        guard.onFailure(clock.instant());
      }
      throw ex;
    } finally {
      if (guard != null && permitAcquired) {
        guard.release();
      }
      sample.stop(
          meterRegistry.timer(
              METRIC_NAME,
              "dependency",
              dependencyTag,
              "operation",
              operationTag,
              "outcome",
              outcome));
    }
  }

  private <T> T executeWithRetry(
      String dependency, String operation, Supplier<T> action, OutboundFailurePolicy policy) {
    int maxAttempts = retryProperties.maxAttempts();
    long delayMs = retryProperties.initialInterval();
    for (int attempt = 1; attempt <= maxAttempts; attempt++) {
      try {
        return action.get();
      } catch (RuntimeException ex) {
        boolean retryable = policy.isRetryable(ex);
        if (!retryable || attempt == maxAttempts) {
          log.warn(
              "Outbound call failed dependency={} operation={} attempt={}/{} reason={}",
              dependency,
              operation,
              attempt,
              maxAttempts,
              ex.getClass().getSimpleName());
          throw policy.mapFailure(ex);
        }
        log.debug(
            "Outbound call retry dependency={} operation={} attempt={}/{} reason={}",
            dependency,
            operation,
            attempt,
            maxAttempts,
            ex.getClass().getSimpleName());
        delayMs = sleepBackoff(delayMs);
      }
    }
    throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Outbound call failed");
  }

  private long sleepBackoff(long delayMs) {
    try {
      Thread.sleep(delayMs);
      return (long) (delayMs * retryProperties.multiplier());
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Outbound call interrupted", ex);
    }
  }

  private DependencyGuard guardFor(String dependency) {
    return guards.computeIfAbsent(dependency, key -> new DependencyGuard(resilienceProperties));
  }

  private static boolean isCircuitFailure(RuntimeException ex) {
    return !(ex instanceof ApiException apiException)
        || apiException.getErrorCode() == ErrorCode.DEPENDENCY_UNAVAILABLE;
  }

  private static ApiException dependencyUnavailable(String message) {
    return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, message);
  }

  private static String tag(String value, String fallback) {
    if (value == null || value.isBlank()) {
      return fallback;
    }
    String normalized = value.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
    return normalized.length() > 64 ? normalized.substring(0, 64) : normalized;
  }

  private enum Admission {
    ADMITTED,
    CIRCUIT_OPEN,
    SATURATED
  }

  private enum CircuitState {
    CLOSED,
    OPEN,
    HALF_OPEN
  }

  /** Garde par dépendance : semaphore de bulkhead + état du circuit breaker. */
  private static final class DependencyGuard {

    private final Semaphore semaphore;
    private final int failureThreshold;
    private final java.time.Duration openDuration;
    private CircuitState state = CircuitState.CLOSED;
    private int consecutiveFailures;
    private Instant openedUntil;
    private boolean probeInProgress;

    private DependencyGuard(AspenOperationsProperties.ResilienceProperties resilience) {
      this.semaphore = new Semaphore(resilience.maxConcurrentCalls());
      this.failureThreshold = resilience.failureThreshold();
      this.openDuration = resilience.openDuration();
    }

    private synchronized Admission admit(Instant now) {
      if (state == CircuitState.OPEN) {
        if (now.isBefore(openedUntil) || probeInProgress) {
          return Admission.CIRCUIT_OPEN;
        }
        state = CircuitState.HALF_OPEN;
        probeInProgress = true;
      } else if (state == CircuitState.HALF_OPEN && probeInProgress) {
        return Admission.CIRCUIT_OPEN;
      } else if (state == CircuitState.HALF_OPEN) {
        probeInProgress = true;
      }
      if (!semaphore.tryAcquire()) {
        if (state == CircuitState.HALF_OPEN) {
          probeInProgress = false;
        }
        return Admission.SATURATED;
      }
      return Admission.ADMITTED;
    }

    private synchronized void onSuccess() {
      state = CircuitState.CLOSED;
      consecutiveFailures = 0;
      openedUntil = null;
      probeInProgress = false;
    }

    private synchronized void onFailure(Instant now) {
      consecutiveFailures++;
      if (state == CircuitState.HALF_OPEN || consecutiveFailures >= failureThreshold) {
        state = CircuitState.OPEN;
        openedUntil = now.plus(openDuration);
        probeInProgress = false;
      }
    }

    private void release() {
      semaphore.release();
    }
  }
}
