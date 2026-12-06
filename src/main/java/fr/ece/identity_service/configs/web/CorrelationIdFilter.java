package fr.ece.identity_service.configs.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Propage ou génère un identifiant de corrélation par requête HTTP dans le MDC et l'en-tête de
 * réponse.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

  public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
  public static final String MDC_TRACE_ID_KEY = "traceId";
  public static final String TRACE_ID_ATTRIBUTE = CorrelationIdFilter.class.getName() + ".TRACE_ID";

  private static final Pattern SAFE_CORRELATION_ID = Pattern.compile("^[a-zA-Z0-9._-]{1,100}$");

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String correlationId = sanitizeOrGenerate(request.getHeader(CORRELATION_ID_HEADER));
    MDC.put(MDC_TRACE_ID_KEY, correlationId);
    request.setAttribute(TRACE_ID_ATTRIBUTE, correlationId);
    response.setHeader(CORRELATION_ID_HEADER, correlationId);
    try {
      filterChain.doFilter(request, response);
    } finally {
      MDC.remove(MDC_TRACE_ID_KEY);
    }
  }

  /**
   * Extrait le traceId actif depuis le MDC ou les attributs de la requête.
   *
   * @param request requête HTTP courante
   * @return identifiant de corrélation non nul
   */
  public static String resolveTraceId(HttpServletRequest request) {
    String mdcValue = MDC.get(MDC_TRACE_ID_KEY);
    if (mdcValue != null && !mdcValue.isBlank()) {
      return mdcValue;
    }
    if (request != null) {
      Object attr = request.getAttribute(TRACE_ID_ATTRIBUTE);
      if (attr instanceof String traceId && !traceId.isBlank()) {
        return traceId;
      }
    }
    return UUID.randomUUID().toString();
  }

  private static String sanitizeOrGenerate(String rawHeader) {
    if (rawHeader == null) {
      return UUID.randomUUID().toString();
    }
    String trimmed = rawHeader.trim();
    if (!SAFE_CORRELATION_ID.matcher(trimmed).matches()) {
      return UUID.randomUUID().toString();
    }
    return trimmed;
  }
}
