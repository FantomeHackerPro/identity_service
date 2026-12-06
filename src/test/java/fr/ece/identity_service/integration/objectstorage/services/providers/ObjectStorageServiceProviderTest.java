package fr.ece.identity_service.integration.objectstorage.services.providers;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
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
import fr.ece.identity_service.integration.objectstorage.dtos.request.PresignedUploadRequest;
import fr.ece.identity_service.integration.objectstorage.dtos.response.PresignedUploadResponse;
import fr.ece.identity_service.integration.objectstorage.dtos.response.StoredObjectMetadata;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ObjectStorageServiceProviderTest {

  private WireMockServer wireMock;
  private ObjectStorageServiceProvider provider;

  @BeforeEach
  void setUp() {
    wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
    wireMock.start();
    provider =
        new ObjectStorageServiceProvider(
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
  void shouldRetryTransientUploadInitHandleNotFoundMetadataAndFailClosed() {
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/objects/presigned-upload"))
            .inScenario("upload-retry")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(aResponse().withStatus(503))
            .willSetStateTo("ok"));
    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/objects/presigned-upload"))
            .inScenario("upload-retry")
            .whenScenarioStateIs("ok")
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody(
                        """
                        {
                          "uploadUrl": "https://storage.aspen.local/upload/signed-123",
                          "expiresAt": "2026-12-06T07:00:00Z",
                          "requiredHeaders": {"Content-Type": "application/pdf"}
                        }
                        """)));

    PresignedUploadResponse upload =
        provider.createPresignedUpload(
            new PresignedUploadRequest("users/1/cert.pdf", "application/pdf", 1048576, 900));

    assertThat(upload.uploadUrl()).isEqualTo("https://storage.aspen.local/upload/signed-123");
    wireMock.verify(2, postRequestedFor(urlEqualTo("/api/v1/objects/presigned-upload")));

    wireMock.stubFor(
        WireMock.get(urlPathEqualTo("/api/v1/objects/metadata"))
            .willReturn(aResponse().withStatus(404)));
    StoredObjectMetadata missing = provider.inspectUploadedObject("users/1/missing.pdf");
    assertThat(missing.objectExists()).isFalse();

    wireMock.stubFor(
        WireMock.post(urlEqualTo("/api/v1/objects/presigned-download"))
            .willReturn(aResponse().withStatus(500)));
    assertThatThrownBy(() -> provider.createPresignedDownload("users/1/cert.pdf", 300))
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    wireMock.verify(3, postRequestedFor(urlEqualTo("/api/v1/objects/presigned-download")));
  }
}
