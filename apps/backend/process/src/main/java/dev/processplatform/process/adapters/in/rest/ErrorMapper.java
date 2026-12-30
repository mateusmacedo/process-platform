package dev.processplatform.process.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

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
  private static final int CONTENT_TOO_LARGE = 413;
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
    if (!error.fields().isEmpty()) {
      return ErrorReplies.reply(status, error.code().value(),
          error.getMessage(), fieldsOf(error), headers);
    }
    return ErrorReplies.reply(status, error.code().value(),
        error.getMessage(), headers);
  }

  @ServerExceptionMapper
  public Response contract(InvalidContract refused, HttpHeaders headers) {
    int status = refused.code() == InvalidContract.Code.TOO_LARGE
        ? CONTENT_TOO_LARGE
        : BAD_REQUEST;
    return ErrorReplies.reply(status, refused.code().value(),
        refused.getMessage(), headers);
  }

  private static List<ErrorResponse.Field> fieldsOf(ProcessError error) {
    List<ErrorResponse.Field> fields = new ArrayList<>();
    for (ProcessError.FieldRefusal refusal : error.fields()) {
      fields.add(new ErrorResponse.Field(refusal.name(), refusal.message()));
    }
    return fields;
  }

  private static int statusOf(ProcessError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN -> FORBIDDEN;
      case NOT_FOUND, CONNECTION_NOT_FOUND -> NOT_FOUND;
      case CONFLICT, NAME_TAKEN, REVISION_ALREADY_PUBLISHED,
          IDEMPOTENCY_KEY_REUSED, CONNECTION_NAME_TAKEN, CONNECTION_IN_USE,
          PARTNER_IN_USE, SAMPLE_SET_NAME_TAKEN, SAMPLE_SET_LIMIT_REACHED ->
        CONFLICT;
      case SAMPLE_SET_TOO_LARGE -> CONTENT_TOO_LARGE;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
      case PRECONDITION_REQUIRED -> PRECONDITION_REQUIRED;
      case INVALID_GRAPH, INVALID_DESTINATION -> UNPROCESSABLE;
    };
  }
}
