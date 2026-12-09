package dev.playground.process.adapters.in.rest;

import dev.playground.process.core.ProcessError;
import dev.playground.rest.errors.ErrorReplies;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

/**
 * NOTE: traduz o erro de domínio do serviço para o status HTTP. O corpo comum,
 * o erro de validação e a falha inesperada ficam na lib rest-errors (ADR 0034).
 */
public class ErrorMapper {

  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final int CONFLICT = 409;
  private static final int PRECONDITION_FAILED = 412;
  private static final int UNPROCESSABLE = 422;
  private static final int PRECONDITION_REQUIRED = 428;

  @ServerExceptionMapper
  public Response domain(ProcessError error, HttpHeaders headers) {
    int status = statusOf(error.code());
    if (error.code() == ProcessError.Code.INVALID_GRAPH) {
      return Response.status(status).type(MediaType.APPLICATION_JSON)
          .entity(InvalidGraphResponse.of(error,
              ErrorReplies.requestId(headers)))
          .build();
    }
    return ErrorReplies.reply(status, error.code().value(),
        error.getMessage(), headers);
  }

  private static int statusOf(ProcessError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case CONFLICT, NAME_TAKEN, REVISION_ALREADY_PUBLISHED,
          IDEMPOTENCY_KEY_REUSED ->
        CONFLICT;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
      case PRECONDITION_REQUIRED -> PRECONDITION_REQUIRED;
      case INVALID_GRAPH -> UNPROCESSABLE;
    };
  }
}
