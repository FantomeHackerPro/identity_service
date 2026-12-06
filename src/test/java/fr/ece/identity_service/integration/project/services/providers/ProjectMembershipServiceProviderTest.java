package fr.ece.identity_service.integration.project.services.providers;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import fr.ece.identity_service.configs.exception.ApiException;
import fr.ece.identity_service.configs.exception.ErrorCode;
import fr.ece.identity_service.configs.properties.AspenOperationsProperties;
import fr.ece.identity_service.configs.web.RestClientSupport;
import fr.ece.identity_service.integration.project.dtos.response.ContextMembershipVerifyResponse;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProjectMembershipServiceProviderTest {

  private WireMockServer wireMock;
  private ProjectMembershipServiceProvider provider;

  @BeforeEach
  void setUp() {
    wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    wireMock.start();
    provider =
        new ProjectMembershipServiceProvider(
            RestClientSupport.buildRestClient(wireMock.baseUrl(), 1000, 1000),
            new AspenOperationsProperties.RetryProperties(3, 5, 1.5));
  }

  @AfterEach
  void tearDown() {
    if (wireMock != null) {
      wireMock.stop();
    }
  }

  @Test
  void shouldRetryTransientPmFailureAndFailClosedWhenUnavailable() {
    UUID orgId = UUID.randomUUID();
    UUID memberId = UUID.randomUUID();

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/memberships/verify"))
            .inScenario("pm-retry")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(aResponse().withStatus(503))
            .willSetStateTo("ok"));
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/memberships/verify"))
            .inScenario("pm-retry")
            .whenScenarioStateIs("ok")
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "member": true,
                          "memberIdentityIds": ["%s"],
                          "sharedOrganization": true,
                          "sharedProject": false
                        }
                        """
                            .formatted(memberId))));

    ContextMembershipVerifyResponse res =
        provider.verifyContextMembership("kc-requester", orgId, null, null);
    assertThat(res.isMember()).isTrue();
    assertThat(res.memberIdentityIds()).containsExactly(memberId);
    wireMock.verify(2, postRequestedFor(urlEqualTo("/api/v1/memberships/verify")));

    wireMock.resetAll();
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/memberships/verify"))
            .willReturn(aResponse().withStatus(500)));
    assertThatThrownBy(() -> provider.verifyContextMembership("kc-requester", orgId, null, null))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    wireMock.verify(3, postRequestedFor(urlEqualTo("/api/v1/memberships/verify")));
  }
}
