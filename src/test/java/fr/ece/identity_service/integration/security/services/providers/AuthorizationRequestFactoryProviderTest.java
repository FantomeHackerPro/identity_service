package fr.ece.identity_service.integration.security.services.providers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.enums.ScopeType;
import fr.ece.identity_service.integration.security.dtos.request.AuthorizationDecisionRequest;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuthorizationRequestFactoryProviderTest {

  private final AuthorizationRequestFactoryProvider factory =
      new AuthorizationRequestFactoryProvider();

  @Test
  void shouldBuildPlatformRequestFromServerSideValues() {
    AuthorizationDecisionRequest request = factory.platform("actor-1", "identity.read", "target-9");

    assertThat(request.actorId()).isEqualTo("actor-1");
    assertThat(request.action()).isEqualTo("identity.read");
    assertThat(request.resourceType()).isNull();
    assertThat(request.resourceId()).isEqualTo("target-9");
    assertThat(request.scopeType()).isEqualTo(ScopeType.PLATFORM);
    assertThat(request.scopeId()).isNull();
    assertThat(request.context()).isNull();
  }

  @Test
  void shouldBuildProjectScopedRequestWithResourceTypeAndContext() {
    AuthorizationDecisionRequest request =
        factory.create(
            "actor-2",
            "PROJECT_READ",
            "project",
            "project-456",
            ScopeType.PROJECT,
            "project-456",
            Map.of("source", "identity-service"));

    assertThat(request.resourceType()).isEqualTo("project");
    assertThat(request.scopeType()).isEqualTo(ScopeType.PROJECT);
    assertThat(request.scopeId()).isEqualTo("project-456");
    assertThat(request.context()).containsEntry("source", "identity-service");
  }

  @Test
  void shouldRejectBlankActorOrAction() {
    assertThatThrownBy(
            () -> factory.create("  ", "identity.read", null, null, ScopeType.PLATFORM, null, null))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));

    assertThatThrownBy(() -> factory.platform("actor-1", null, null))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));
  }

  @Test
  void shouldRejectIncoherentScopeTypeAndScopeId() {
    assertThatThrownBy(
            () ->
                factory.create(
                    "actor-1",
                    "identity.read",
                    null,
                    null,
                    ScopeType.PLATFORM,
                    "should-be-forbidden",
                    null))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));

    assertThatThrownBy(
            () ->
                factory.create(
                    "actor-1", "PROJECT_READ", "project", "p-1", ScopeType.PROJECT, null, null))
        .isInstanceOf(ApiException.class)
        .satisfies(
            ex ->
                assertThat(((ApiException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.VALIDATION_ERROR));
  }
}
