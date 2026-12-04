package dev.playground.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.MDC;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ErrorRepliesTest {

  private final HttpHeaders headers = mock(HttpHeaders.class);

  @AfterEach
  void forgetTheInvocation() {
    MDC.remove("AWSRequestId");
  }

  @Test
  void repliesWithTheCommonBodyAsJson() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = ErrorReplies.reply(409, "conflict", "Já existe",
        headers);

    assertEquals(409, response.getStatus());
    assertEquals(MediaType.APPLICATION_JSON_TYPE, response.getMediaType());
    assertEquals(ErrorResponse.of("conflict", "Já existe", "req-1"),
        response.getEntity());
  }

  @Test
  void usesTheLambdaInvocationIdAsTheRequestId() {
    MDC.put("AWSRequestId", "lambda-1");
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    assertEquals("lambda-1", ErrorReplies.requestId(headers));
  }

  @Test
  void usesTheRequestIdHeaderOutsideTheLambda() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    assertEquals("req-1", ErrorReplies.requestId(headers));
  }

  @Test
  void generatesARequestIdWhenTheHeaderIsMissing() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn(null);

    assertFalse(ErrorReplies.requestId(headers).isBlank());
  }

  @Test
  void generatesARequestIdWhenTheHeaderIsBlank() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("  ");

    assertFalse(ErrorReplies.requestId(headers).isBlank());
  }
}
