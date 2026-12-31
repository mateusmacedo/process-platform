package dev.processplatform.task.adapters.in.rest;

import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.TaskError;
import jakarta.ws.rs.core.HttpHeaders;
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
  private static final int GONE = 410;
  private static final int PRECONDITION_FAILED = 412;
  private static final int TOO_LARGE = 413;
  private static final int PRECONDITION_REQUIRED = 428;
  private static final int UNPROCESSABLE = 422;
  private static final int TOO_MANY_REQUESTS = 429;

  @ServerExceptionMapper
  public Response domain(TaskError error, HttpHeaders headers) {
    if (error.fields().isEmpty()) {
      return ErrorReplies.reply(statusOf(error.code()), error.code().value(),
          error.getMessage(), headers);
    }
    return ErrorReplies.reply(statusOf(error.code()), error.code().value(),
        error.getMessage(), error.fields().stream()
            .map(field -> new ErrorResponse.Field(field.name(),
                field.message()))
            .toList(),
        headers);
  }

  private static int statusOf(TaskError.Code code) {
    return switch (code) {
      case INVALID_INPUT, FILE_TYPE_NOT_ACCEPTED, TOO_MANY_CHECKED_VALUES ->
        BAD_REQUEST;
      case FORBIDDEN, NOT_ELIGIBLE, NOT_ASSIGNEE -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case CONFLICT, TASK_CLOSED, RUN_PAUSED, IDEMPOTENCY_KEY_REUSED,
          TASK_ALREADY_CLAIMED, TASK_EXPIRED, TASK_SUPERSEDED, TOO_MANY_FILES,
          FIELD_CHECK_UNAVAILABLE ->
        CONFLICT;
      case ASSIGNEE_NOT_MEMBER, FIELD_CHECK_REFUSED -> UNPROCESSABLE;
      case TOO_MANY_CHECKS -> TOO_MANY_REQUESTS;
      case CHANGES_CURSOR_EXPIRED -> GONE;
      case FILE_TOO_LARGE -> TOO_LARGE;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
      case PRECONDITION_REQUIRED -> PRECONDITION_REQUIRED;
    };
  }
}
