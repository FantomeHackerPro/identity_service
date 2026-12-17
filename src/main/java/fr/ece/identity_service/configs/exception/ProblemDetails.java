package fr.ece.identity_service.configs.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

/**
 * Négociation progressive du format d'erreur RFC 9457 ({@code application/problem+json}) tout en
 * préservant le format historique {@link ApiErrorResponse} ({@code INC-18-019/020}).
 */
public final class ProblemDetails {

  /** Préfixe URN des types d'erreur ASPEN. */
  public static final String TYPE_PREFIX = "urn:aspen:identity:error:";

  private ProblemDetails() {}

  /** Indique si le client accepte explicitement {@code application/problem+json}. */
  public static boolean acceptsProblemJson(HttpServletRequest request) {
    String accept = request.getHeader("Accept");
    return accept != null
        && java.util.Arrays.stream(accept.split(","))
            .map(value -> value.trim().toLowerCase(java.util.Locale.ROOT))
            .anyMatch(
                value ->
                    value.equals(MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                        || value.startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE + ";"));
  }

  /**
   * Construit un {@link ProblemDetail} RFC 9457 : {@code type} URN stable, {@code title} = message
   * par défaut du code, {@code detail} = message client sûr, {@code instance} = chemin, extensions
   * {@code code} et {@code traceId}.
   */
  public static ProblemDetail toProblemDetail(
      ErrorCode errorCode, String message, HttpServletRequest request, String traceId) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.valueOf(errorCode.getStatus().value()),
            message == null || message.isBlank() ? errorCode.getDefaultMessage() : message);
    problem.setType(URI.create(TYPE_PREFIX + errorCode.name()));
    problem.setTitle(errorCode.getDefaultMessage());
    problem.setInstance(URI.create(request.getRequestURI()));
    problem.setProperty("code", errorCode.name());
    problem.setProperty("traceId", traceId);
    return problem;
  }

  /**
   * Variante {@link Map} du ProblemDetail pour les points d'entrée sécurité qui écrivent la réponse
   * manuellement (hors MVC) : garantit la forme RFC 9457 à plat.
   */
  public static Map<String, Object> toProblemMap(
      ErrorCode errorCode, String message, String path, String traceId) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("type", TYPE_PREFIX + errorCode.name());
    map.put("title", errorCode.getDefaultMessage());
    map.put("status", errorCode.getStatus().value());
    map.put(
        "detail", message == null || message.isBlank() ? errorCode.getDefaultMessage() : message);
    map.put("instance", path);
    map.put("code", errorCode.name());
    map.put("traceId", traceId);
    return map;
  }
}
