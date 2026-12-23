package dev.processplatform.rest.errors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

class ErrorRepliesTest {

  private final HttpHeaders headers = mock(HttpHeaders.class);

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
  void listsTheRefusedFieldsWhenTheErrorHasThem() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    List<ErrorResponse.Field> fields = List
        .of(new ErrorResponse.Field("amount", "Valor recebe um número."));

    Response response = ErrorReplies.reply(422, "invalid_card_fields",
        "Valores recusados", fields, headers);

    assertEquals(422, response.getStatus());
    assertEquals(ErrorResponse.of("invalid_card_fields", "Valores recusados",
        "req-1", fields), response.getEntity());
    assertEquals(fields,
        ((ErrorResponse) response.getEntity()).error().fields());
  }

  @Test
  void usesTheIdOfTheRequestHeader() {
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
