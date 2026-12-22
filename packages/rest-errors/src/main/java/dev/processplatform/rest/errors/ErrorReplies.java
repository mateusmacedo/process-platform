package dev.processplatform.rest.errors;

import java.util.List;
import java.util.UUID;

import org.jboss.logging.MDC;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Monta a resposta de erro com o corpo comum. O {@code requestId} é o da
 * invocação da Lambda; em container, o do cabeçalho {@code X-Request-Id} ou um
 * gerado aqui. O mapper de cada serviço usa {@link #reply} para traduzir o erro
 * de domínio dele.
 */
public final class ErrorReplies {

  private static final String LAMBDA_REQUEST_ID = "AWSRequestId";
  private static final String REQUEST_ID_HEADER = "X-Request-Id";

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

  public static String requestId(HttpHeaders headers) {
    Object fromLambda = MDC.get(LAMBDA_REQUEST_ID);
    if (fromLambda != null) {
      return fromLambda.toString();
    }
    String fromHeader = headers.getHeaderString(REQUEST_ID_HEADER);
    if (fromHeader != null && !fromHeader.isBlank()) {
      return fromHeader;
    }
    return UUID.randomUUID().toString();
  }

  static Response json(int status, ErrorResponse body) {
    return Response.status(status).type(MediaType.APPLICATION_JSON)
        .entity(body).build();
  }
}
