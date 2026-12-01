package dev.playground.access.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.playground.access.core.AccessError;
import jakarta.ws.rs.core.HttpHeaders;
import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ErrorMapperTest {

  private final ErrorMapper mapper = new ErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  @AfterEach
  void forgetTheInvocation() {
    MDC.remove("AWSRequestId");
  }

  @Test
  void usesTheLambdaInvocationIdAsTheRequestId() {
    MDC.put("AWSRequestId", "lambda-1");
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    assertEquals("lambda-1", requestIdOf(AccessError.notFound("x")));
  }

  @Test
  void generatesARequestIdWhenTheHeaderIsBlank() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("  ");

    assertFalse(requestIdOf(AccessError.notFound("x")).isBlank());
  }

  private String requestIdOf(AccessError error) {
    ErrorResponse body = (ErrorResponse) mapper.domain(error, headers)
        .getEntity();
    return body.error().requestId();
  }
}
