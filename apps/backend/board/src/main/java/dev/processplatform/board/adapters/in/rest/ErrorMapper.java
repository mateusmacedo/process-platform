package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * NOTE: traduz o erro de domínio do serviço para o status HTTP, com os campos
 * recusados em {@code fields} quando o erro os traz. O corpo comum, o erro de
 * validação e a falha inesperada ficam na lib rest-errors (ADR 0034).
 */
public class ErrorMapper {

  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final int CONFLICT = 409;
  private static final int GONE = 410;
  private static final int PRECONDITION_FAILED = 412;
  private static final int CONTENT_TOO_LARGE = 413;
  private static final int UNPROCESSABLE_CONTENT = 422;
  private static final int SERVICE_UNAVAILABLE = 503;

  @ServerExceptionMapper
  public Response domain(BoardError error, HttpHeaders headers) {
    int status = statusOf(error.code());
    if (error.code() == BoardError.Code.CARD_GUARDED_COLUMN) {
      return guarded(error, headers);
    }
    if (error.fields().isEmpty()) {
      return ErrorReplies.reply(status, error.code().value(),
          error.getMessage(), headers);
    }
    return ErrorReplies.reply(status, error.code().value(), error.getMessage(),
        fieldsOf(error.fields()), headers);
  }

  /**
   * O corpo comum de erro com as ações que a coluna protegida oferece no
   * lugar do movimento ({@link GuardedColumnResponse}).
   */
  private static Response guarded(BoardError error, HttpHeaders headers) {
    GuardedColumnResponse body = new GuardedColumnResponse(
        new GuardedColumnResponse.Detail(error.code().value(),
            error.getMessage(), ErrorReplies.requestId(headers),
            error.allowedActions()));
    return Response.status(CONFLICT).type(MediaType.APPLICATION_JSON)
        .entity(body).build();
  }

  private static List<ErrorResponse.Field> fieldsOf(
      List<FieldRefusal> refused) {
    List<ErrorResponse.Field> fields = new ArrayList<>();
    for (FieldRefusal refusal : refused) {
      fields.add(new ErrorResponse.Field(refusal.name(), refusal.message()));
    }
    return fields;
  }

  private static int statusOf(BoardError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN, WORKSPACE_DELETED -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case CONFLICT, COLUMN_WIP_LIMIT, COLUMN_LOCKED, COLUMN_HAS_CARDS,
          COLUMN_WIP_BELOW_OCCUPANCY, BOARD_HAS_CARDS, IDEMPOTENCY_KEY_REUSED,
          CARD_TYPE_IN_USE, CARD_BLOCKED, CARD_HAS_ACTIVE_RUN,
          CARD_GUARDED_COLUMN, COLUMN_IN_USE, TASK_CLOSED, TASK_DELEGATED,
          RUN_PAUSED, CAPACITY_WAIT_NOT_EXPIRED ->
        CONFLICT;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
      case INVALID_CARD_FIELDS, BINDING_INVALID, AUTOMATION_INVALID ->
        UNPROCESSABLE_CONTENT;
      case ATTACHMENT_TOO_LARGE -> CONTENT_TOO_LARGE;
      case PROCESS_UNAVAILABLE, TASK_UNAVAILABLE -> SERVICE_UNAVAILABLE;
      case CHANGES_CURSOR_EXPIRED -> GONE;
    };
  }
}
