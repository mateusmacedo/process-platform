package dev.processplatform.rest.errors;

import java.util.List;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Monta a resposta de erro com o corpo comum. O {@code requestId} é o que o
 * {@link RequestIds} deu ao pedido, o mesmo do log. O mapper de cada serviço usa
 * {@link #reply} para traduzir o erro de domínio dele.
 */
public final class ErrorReplies {

  private ErrorReplies() {
  }

  public static Response reply(int status, String code, String message,
      HttpHeaders headers) {
    return json(status, ErrorResponse.of(code, message, requestId(headers)));
  }

  /** A resposta de erro que lista os campos recusados, em {@code fields}. */
  public static Response reply(int status, String code, String message,
      List<ErrorResponse.Field> fields, HttpHeaders headers) {
    return json(status,
        ErrorResponse.of(code, message, requestId(headers), fields));
  }

  /** O id do pedido, lido do cabeçalho que o {@link RequestIds} gravou. */
  public static String requestId(HttpHeaders headers) {
    return RequestIds.accepted(headers.getHeaderString(RequestIds.HEADER));
  }

  static Response json(int status, ErrorResponse body) {
    return Response.status(status).type(MediaType.APPLICATION_JSON)
        .entity(body).build();
  }
}
