package fr.ece.identity_service.configs.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

  private final CorrelationIdFilter filter = new CorrelationIdFilter();

  @Test
  void shouldPropagateValidCorrelationIdHeaderAndClearMdcAfterFilter() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(CorrelationIdFilter.CORRELATION_ID_HEADER, "req-abc_123.45");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(
        request,
        response,
        (req, res) ->
            assertThat(MDC.get(CorrelationIdFilter.MDC_TRACE_ID_KEY)).isEqualTo("req-abc_123.45"));

    assertThat(response.getHeader(CorrelationIdFilter.CORRELATION_ID_HEADER))
        .isEqualTo("req-abc_123.45");
    assertThat(MDC.get(CorrelationIdFilter.MDC_TRACE_ID_KEY)).isNull();
  }

  @Test
  void shouldGenerateUuidWhenHeaderMissingOrUnsafe() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(CorrelationIdFilter.CORRELATION_ID_HEADER, "bad\nvalue");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, new MockFilterChain());

    String generated = response.getHeader(CorrelationIdFilter.CORRELATION_ID_HEADER);
    assertThat(generated).isNotBlank();
    assertThat(UUID.fromString(generated)).isNotNull();
  }
}
