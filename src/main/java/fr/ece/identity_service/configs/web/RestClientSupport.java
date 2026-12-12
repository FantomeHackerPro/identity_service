package fr.ece.identity_service.configs.web;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Fabrique utilitaire de {@link RestClient} avec timeouts explicites de connexion et lecture. */
public final class RestClientSupport {

  private RestClientSupport() {}

  public static RestClient buildRestClient(
      String baseUrl, int connectionTimeoutMs, int readTimeoutMs) {
    return buildRestClient(baseUrl, connectionTimeoutMs, readTimeoutMs, List.of());
  }

  /**
   * Construit un {@link RestClient} avec timeouts explicites et intercepteurs optionnels (par
   * exemple propagation du JWT utilisateur et du correlationId vers un service externe).
   */
  public static RestClient buildRestClient(
      String baseUrl,
      int connectionTimeoutMs,
      int readTimeoutMs,
      List<ClientHttpRequestInterceptor> interceptors) {
    HttpClient httpClient =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofMillis(connectionTimeoutMs))
            .build();
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
    RestClient.Builder builder =
        RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory);
    interceptors.forEach(builder::requestInterceptor);
    return builder.build();
  }
}
