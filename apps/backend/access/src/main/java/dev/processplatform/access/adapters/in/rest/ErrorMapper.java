package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.IdempotencyRefusal;
import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;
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
  private static final int PRECONDITION_FAILED = 412;
  private static final int PRECONDITION_REQUIRED = 428;
  private static final int SERVICE_UNAVAILABLE = 503;
  private static final String KEY_REUSED = "idempotency_key_reused";

  @ServerExceptionMapper
  public Response domain(AccessError error, HttpHeaders headers) {
    return error.field()
        .map(field -> ErrorReplies.reply(statusOf(error.code()),
            error.code().value(), error.getMessage(),
            List.of(new ErrorResponse.Field(field, error.getMessage())),
            headers))
        .orElseGet(() -> ErrorReplies.reply(statusOf(error.code()),
            error.code().value(), error.getMessage(), headers));
  }

  @ServerExceptionMapper
  public Response idempotency(IdempotencyRefusal refusal, HttpHeaders headers) {
    return switch (refusal.code()) {
      case INVALID_KEY -> ErrorReplies.reply(BAD_REQUEST,
          AccessError.Code.INVALID_INPUT.value(), refusal.getMessage(),
          headers);
      case KEY_REUSED -> ErrorReplies.reply(CONFLICT, KEY_REUSED,
          refusal.getMessage(), headers);
    };
  }

  @ServerExceptionMapper
  public Response contended(ReceiptContended contended, HttpHeaders headers) {
    return ErrorReplies.reply(CONFLICT, AccessError.Code.CONFLICT.value(),
        contended.getMessage(), headers);
  }

  private static int statusOf(AccessError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN, PERSON_INACTIVE -> FORBIDDEN;
      case NOT_FOUND, IDENTITY_NOT_FOUND -> NOT_FOUND;
      case CONFLICT, ALREADY_MEMBER, ROLE_IN_USE, SUPERVISOR_IN_USE,
          GROUP_NAME_TAKEN, AGENT_NAME_TAKEN,
          LAST_ADMIN_ROLE, LAST_PLATFORM_ADMIN,
          ALREADY_INACTIVE, ALREADY_ACTIVE, IDENTITY_EXISTS ->
        CONFLICT;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
      case PRECONDITION_REQUIRED -> PRECONDITION_REQUIRED;
      case IDENTITY_UNAVAILABLE -> SERVICE_UNAVAILABLE;
    };
  }
}
