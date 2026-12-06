package fr.ece.identity_service.configs.web;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Fabrique utilitaire de {@link RestClient} avec timeouts explicites de connexion et lecture. */
public final class RestClientSupport {

  private RestClientSupport() {}

  public static RestClient buildRestClient(
      String baseUrl, int connectionTimeoutMs, int readTimeoutMs) {
    HttpClient httpClient =
        HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofMillis(connectionTimeoutMs))
            .build();
    JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
    return RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
  }
}
