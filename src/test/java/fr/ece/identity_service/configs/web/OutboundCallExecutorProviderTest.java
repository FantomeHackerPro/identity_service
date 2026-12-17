package fr.ece.identity_service.configs.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

/** Tests de {@link OutboundCallExecutorProvider} : retry borné, circuit breaker, bulkhead. */
class OutboundCallExecutorProviderTest {

  private static final OutboundFailurePolicy POLICY =
      OutboundFailurePolicies.standard("Dependency unavailable");

  @Test
  void shouldRetryTransientFailureAndSucceed() {
    OutboundCallExecutorProvider executor = executor(retry(3, 1, 1.0), resilience(true));
    AtomicInteger attempts = new AtomicInteger();

    String result =
        executor.execute(
            "security-service",
            "decide",
            () -> {
              if (attempts.incrementAndGet() == 1) {
                throw new ResourceAccessException("connection reset");
              }
              return "ok";
            },
            POLICY);

    assertThat(result).isEqualTo("ok");
    assertThat(attempts).hasValue(2);
  }

  @Test
  void shouldRetryServerErrorAndFailClosedAfterMaxAttempts() {
    OutboundCallExecutorProvider executor = executor(retry(2, 1, 1.0), resilience(false));
    AtomicInteger attempts = new AtomicInteger();

    assertThatThrownBy(
            () ->
                executor.execute(
                    "project-management",
                    "verify",
                    () -> {
                      attempts.incrementAndGet();
                      throw new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE);
                    },
                    POLICY))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    assertThat(attempts).hasValue(2);
  }

  @Test
  void shouldNotRetryNonTransientApiException() {
    OutboundCallExecutorProvider executor = executor(retry(3, 1, 1.0), resilience(false));
    AtomicInteger attempts = new AtomicInteger();
    ApiException failure = new ApiException(ErrorCode.VALIDATION_ERROR, "invalid payload");

    assertThatThrownBy(
            () ->
                executor.execute(
                    "notification-service",
                    "sync",
                    () -> {
                      attempts.incrementAndGet();
                      throw failure;
                    },
                    POLICY))
        .isSameAs(failure);
    assertThat(attempts).hasValue(1);
  }

  @Test
  void shouldOpenCircuitAndRejectWithoutCallingDependency() {
    MutableClock clock = new MutableClock(Instant.parse("2026-12-16T10:00:00Z"));
    OutboundCallExecutorProvider executor =
        executor(
            retry(1, 1, 1.0),
            new AspenOperationsProperties.ResilienceProperties(true, 8, 2, Duration.ofSeconds(30)),
            clock);
    AtomicInteger attempts = new AtomicInteger();
    AtomicReference<Boolean> fail = new AtomicReference<>(true);

    java.util.function.Supplier<String> call =
        () -> {
          attempts.incrementAndGet();
          if (fail.get()) {
            throw new ResourceAccessException("dependency down");
          }
          return "recovered";
        };

    assertThatThrownBy(() -> executor.execute("object-storage", "upload", call, POLICY))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> executor.execute("object-storage", "upload", call, POLICY))
        .isInstanceOf(ApiException.class);
    assertThat(attempts).hasValue(2);

    assertThatThrownBy(() -> executor.execute("object-storage", "upload", call, POLICY))
        .isInstanceOf(ApiException.class)
        .hasMessageContaining("circuit open");
    assertThat(attempts).hasValue(2);

    fail.set(false);
    clock.advanceSeconds(31);
    assertThat(executor.execute("object-storage", "upload", call, POLICY)).isEqualTo("recovered");
    assertThat(executor.execute("object-storage", "upload", call, POLICY)).isEqualTo("recovered");
    assertThat(attempts).hasValue(4);
  }

  @Test
  void shouldRejectCallWhenBulkheadIsSaturated() throws InterruptedException {
    OutboundCallExecutorProvider executor =
        executor(
            retry(1, 1, 1.0),
            new AspenOperationsProperties.ResilienceProperties(
                true, 1, 100, Duration.ofSeconds(30)),
            new MutableClock(Instant.parse("2026-12-16T10:00:00Z")));
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    AtomicReference<String> firstResult = new AtomicReference<>();
    AtomicReference<Throwable> firstError = new AtomicReference<>();
    AtomicInteger secondAttempts = new AtomicInteger();

    Thread first =
        new Thread(
            () -> {
              try {
                firstResult.set(
                    executor.execute(
                        "security-service",
                        "decide",
                        () -> {
                          entered.countDown();
                          try {
                            release.await(5, TimeUnit.SECONDS);
                          } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                          }
                          return "first";
                        },
                        POLICY));
              } catch (Throwable ex) {
                firstError.set(ex);
              }
            });
    first.start();
    assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();

    assertThatThrownBy(
            () ->
                executor.execute(
                    "security-service",
                    "decide",
                    () -> {
                      secondAttempts.incrementAndGet();
                      return "second";
                    },
                    POLICY))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    assertThat(secondAttempts).hasValue(0);

    release.countDown();
    first.join(5000);
    assertThat(firstError.get()).isNull();
    assertThat(firstResult.get()).isEqualTo("first");
  }

  private static AspenOperationsProperties.RetryProperties retry(
      int maxAttempts, long initialInterval, double multiplier) {
    return new AspenOperationsProperties.RetryProperties(maxAttempts, initialInterval, multiplier);
  }

  private static AspenOperationsProperties.ResilienceProperties resilience(boolean enabled) {
    return new AspenOperationsProperties.ResilienceProperties(
        enabled, 16, 3, Duration.ofSeconds(30));
  }

  private static OutboundCallExecutorProvider executor(
      AspenOperationsProperties.RetryProperties retry,
      AspenOperationsProperties.ResilienceProperties resilience) {
    return executor(retry, resilience, new MutableClock(Instant.parse("2026-12-16T10:00:00Z")));
  }

  private static OutboundCallExecutorProvider executor(
      AspenOperationsProperties.RetryProperties retry,
      AspenOperationsProperties.ResilienceProperties resilience,
      Clock clock) {
    return new OutboundCallExecutorProvider(
        new AspenOperationsProperties(retry, resilience), clock, new SimpleMeterRegistry());
  }

  private static final class MutableClock extends Clock {

    private Instant instant;

    private MutableClock(Instant initial) {
      this.instant = initial;
    }

    private void advanceSeconds(long seconds) {
      instant = instant.plusSeconds(seconds);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
