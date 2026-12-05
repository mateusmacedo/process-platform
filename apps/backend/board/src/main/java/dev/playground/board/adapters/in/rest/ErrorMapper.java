package dev.playground.board.adapters.in.rest;

import dev.playground.board.core.BoardError;
import dev.playground.rest.errors.ErrorReplies;
import jakarta.ws.rs.core.HttpHeaders;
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

  @ServerExceptionMapper
  public Response domain(BoardError error, HttpHeaders headers) {
    return ErrorReplies.reply(statusOf(error.code()), error.code().value(),
        error.getMessage(), headers);
  }

  private static int statusOf(BoardError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case CONFLICT, COLUMN_WIP_LIMIT, COLUMN_LOCKED, COLUMN_HAS_CARDS,
          COLUMN_WIP_BELOW_OCCUPANCY, BOARD_HAS_CARDS, IDEMPOTENCY_KEY_REUSED ->
        CONFLICT;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
    };
  }
}
