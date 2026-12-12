package fr.ece.identity_service.configs.web;

import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Propage le correlationId actif (MDC, alimenté par {@link CorrelationIdFilter}) vers un service
 * externe via l'en-tête <code>X-Correlation-Id</code> (PRD d'intégration §12, SEC-INT-F-009).
 *
 * <p>[HYPOTHÈSE OPEN-08] Nom d'en-tête par défaut <code>X-Correlation-Id</code>, à confirmer avec
 * le standard retenu entre services.
 */
public class CorrelationIdPropagationInterceptor implements ClientHttpRequestInterceptor {

  @Override
  public ClientHttpResponse intercept(
      HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
    if (request.getHeaders().getFirst(CorrelationIdFilter.CORRELATION_ID_HEADER) == null) {
      String correlationId = MDC.get(CorrelationIdFilter.MDC_TRACE_ID_KEY);
      if (correlationId != null && !correlationId.isBlank()) {
        request.getHeaders().set(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId);
      }
    }
    return execution.execute(request, body);
  }
}
