package fr.ece.identity_service.integration.security.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.enums.Decision;
import fr.ece.identity_service.enums.ReasonCode;
import fr.ece.identity_service.enums.ScopeType;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import fr.ece.identity_service.integration.security.dtos.response.AuthorizationDecisionResponse;
import fr.ece.identity_service.integration.security.services.SecurityServiceClient;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.http.HttpTimeoutException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.client.ResourceAccessException;

class AuthorizationServiceProviderTest {

  private SecurityServiceClient securityServiceClient;
  private SimpleMeterRegistry meterRegistry;
  private AuthorizationServiceProvider provider;

  @BeforeEach
  void setUp() {
    securityServiceClient = Mockito.mock(SecurityServiceClient.class);
    meterRegistry = new SimpleMeterRegistry();
    provider =
        new AuthorizationServiceProvider(
            securityServiceClient, new AuthorizationRequestFactoryProvider(), meterRegistry);
  }

  @Test
  void shouldAllowOnlyOnLiteralAllowDecision() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.ALLOW, ReasonCode.ALLOWED));

    assertThat(provider.isPermitted("actor-1", "identity.create", null)).isTrue();
    assertThat(timerCount("identity.create", "allowed")).isEqualTo(1L);
  }

  @Test
  void shouldDenyOnDenyUnknownOrMissingDecision() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.DENY, ReasonCode.MISSING_PERMISSION));
    assertThat(provider.isPermitted("actor-1", "identity.create", null)).isFalse();
    assertThat(timerCount("identity.create", "denied")).isEqualTo(1L);

    when(securityServiceClient.decide(any()))
        .thenReturn(new AuthorizationDecisionResponse(null, null, null, null, null, null));
    assertThat(provider.isPermitted("actor-1", "identity.create", null)).isFalse();
  }

  @Test
  void shouldNotCacheDecisionAndReevaluateOnEachCall() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.ALLOW, ReasonCode.ALLOWED))
        .thenReturn(response(Decision.DENY, ReasonCode.MISSING_PERMISSION));

    assertThat(provider.isPermitted("actor-1", "identity.create", null)).isTrue();
    assertThat(provider.isPermitted("actor-1", "identity.create", null)).isFalse();

    Mockito.verify(securityServiceClient, Mockito.times(2)).decide(any());
  }

  @Test
  void shouldBuildServerSideRequestWithPlatformScope() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.ALLOW, ReasonCode.ALLOWED));

    provider.isPermitted("actor-1", "identity.read", "target-9");

    ArgumentCaptor<AuthorizationDecisionRequest> captor =
        ArgumentCaptor.forClass(AuthorizationDecisionRequest.class);
    Mockito.verify(securityServiceClient).decide(captor.capture());
    AuthorizationDecisionRequest request = captor.getValue();
    assertThat(request.actorId()).isEqualTo("actor-1");
    assertThat(request.action()).isEqualTo("identity.read");
    assertThat(request.resourceId()).isEqualTo("target-9");
    assertThat(request.scopeType()).isEqualTo(ScopeType.PLATFORM);
    assertThat(request.scopeId()).isNull();
  }

  @Test
  void shouldTransmitServerDerivedContextOnTheDecisionRequest() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.ALLOW, ReasonCode.ALLOWED));
    Map<String, String> context =
        Map.of("authTime", "2026-01-01T00:00:00Z", "correlationId", "trace-ctx");

    provider.isPermitted("actor-1", "identity.read", "target-9", context);

    ArgumentCaptor<AuthorizationDecisionRequest> captor =
        ArgumentCaptor.forClass(AuthorizationDecisionRequest.class);
    Mockito.verify(securityServiceClient).decide(captor.capture());
    assertThat(captor.getValue().context()).containsExactlyEntriesOf(context);
  }

  @Test
  void shouldSendNullContextWhenNoVerifiableHintIsAvailable() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.ALLOW, ReasonCode.ALLOWED));

    provider.isPermitted("actor-1", "identity.read", null, null);

    ArgumentCaptor<AuthorizationDecisionRequest> captor =
        ArgumentCaptor.forClass(AuthorizationDecisionRequest.class);
    Mockito.verify(securityServiceClient).decide(captor.capture());
    assertThat(captor.getValue().context()).isNull();
  }

  @Test
  void shouldFailClosedAndRecordErrorWhenClientUnavailable() {
    when(securityServiceClient.decide(any()))
        .thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service down"));

    assertThatThrownBy(() -> provider.isPermitted("actor-1", "identity.create", null))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    assertThat(timerCount("identity.create", "error")).isEqualTo(1L);
  }

  @Test
  void shouldCountTimeoutWhenFailureCauseIsATimeout() {
    when(securityServiceClient.decide(any()))
        .thenThrow(
            new ApiException(
                ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Security service unavailable",
                new ResourceAccessException(
                    "read timed out", new HttpTimeoutException("timed out"))));

    assertThatThrownBy(() -> provider.isPermitted("actor-1", "identity.create", null))
        .isInstanceOf(ApiException.class);
    assertThat(meterRegistry.counter("aspen.security.authorization.timeouts").count())
        .isEqualTo(1.0d);
    assertThat(timerCount("identity.create", "error")).isEqualTo(1L);
  }

  @Test
  void shouldNotCountTimeoutWhenFailureIsNotATimeout() {
    when(securityServiceClient.decide(any()))
        .thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service down"));

    assertThatThrownBy(() -> provider.isPermitted("actor-1", "identity.create", null))
        .isInstanceOf(ApiException.class);
    assertThat(meterRegistry.counter("aspen.security.authorization.timeouts").count())
        .isEqualTo(0.0d);
  }

  @Test
  void shouldRejectBlankActorOrActionWithoutCallingClient() {
    assertThat(provider.isPermitted("  ", "identity.create", null)).isFalse();
    assertThat(provider.isPermitted("actor-1", null, null)).isFalse();
    Mockito.verifyNoInteractions(securityServiceClient);
  }

  @Test
  void shouldThrowAccessDeniedOnRequirePermissionWhenDenied() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.DENY, ReasonCode.MISSING_PERMISSION));

    assertThatThrownBy(() -> provider.requirePermission("actor-1", "identity.create", null))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void shouldNotThrowOnRequirePermissionWhenAllowed() {
    when(securityServiceClient.decide(any()))
        .thenReturn(response(Decision.ALLOW, ReasonCode.ALLOWED));

    assertThatCode(() -> provider.requirePermission("actor-1", "identity.create", null))
        .doesNotThrowAnyException();
  }

  @Test
  void shouldPropagateTechnicalFailureInsteadOfDenyingOnRequirePermission() {
    when(securityServiceClient.decide(any()))
        .thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Security service timeout"));

    assertThatThrownBy(() -> provider.requirePermission("actor-1", "identity.create", null))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
  }

  @Test
  void shouldFailClosedOnNestedEvaluationWithinSameThread() {
    when(securityServiceClient.decide(any()))
        .thenAnswer(
            invocation -> {
              assertThat(provider.isPermitted("actor-2", "identity.read", null)).isFalse();
              return response(Decision.ALLOW, ReasonCode.ALLOWED);
            });

    assertThat(provider.isPermitted("actor-1", "identity.create", null)).isTrue();
    Mockito.verify(securityServiceClient, Mockito.times(1)).decide(any());

    assertThat(provider.isPermitted("actor-1", "identity.create", null)).isTrue();
    Mockito.verify(securityServiceClient, Mockito.times(2)).decide(any());
  }

  private AuthorizationDecisionResponse response(Decision decision, ReasonCode reasonCode) {
    return new AuthorizationDecisionResponse(decision, "decision-1", reasonCode, null, null, null);
  }

  private double timerCount(String permission, String outcome) {
    return meterRegistry
        .timer("aspen.security.authorization.checks", "permission", permission, "outcome", outcome)
        .count();
  }
}
