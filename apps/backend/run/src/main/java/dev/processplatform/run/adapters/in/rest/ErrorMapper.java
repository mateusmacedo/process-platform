package dev.processplatform.run.adapters.in.rest;

import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationError;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

/**
 * NOTE: traduz o erro de domínio do serviço para o status HTTP. O corpo comum,
 * o erro de validação e a falha inesperada ficam na lib rest-errors (ADR 0034).
 * Os erros de migração têm mapper próprio: o núcleo de migração não usa
 * {@link RunError}, e o {@code switch} sem {@code default} força um caso por
 * código.
 */
public class ErrorMapper {

  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final int CONFLICT = 409;
  private static final int GONE = 410;
  private static final int PRECONDITION_FAILED = 412;
  private static final int PRECONDITION_REQUIRED = 428;
  private static final int UNPROCESSABLE = 422;
  private static final int TOO_MANY_REQUESTS = 429;

  @ServerExceptionMapper
  public Response domain(RunError error, HttpHeaders headers) {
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

  @ServerExceptionMapper
  public Response migration(MigrationError error, HttpHeaders headers) {
    return ErrorReplies.reply(migrationStatusOf(error.code()),
        error.code().value(), error.getMessage(), headers);
  }

  private static int statusOf(RunError.Code code) {
    return switch (code) {
      case INVALID_INPUT, TOO_MANY_CHECKED_VALUES -> BAD_REQUEST;
      case TOO_MANY_CHECKS -> TOO_MANY_REQUESTS;
      case FORBIDDEN, WORKSPACE_DELETED -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case CONFLICT, RUN_CLOSED, RUN_PAUSED, RUN_NOT_PAUSED,
          ACTIVATION_NOT_WAITING, INCIDENT_RESOLVED, RUN_IS_CHILD,
          IDEMPOTENCY_KEY_REUSED, MIGRATION_IN_PROGRESS, RUN_NOT_MIGRATABLE ->
        CONFLICT;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
      case PRECONDITION_REQUIRED -> PRECONDITION_REQUIRED;
      case RESOLUTION_NOT_ALLOWED, FIELD_CHECK_REFUSED -> UNPROCESSABLE;
      case CHANGES_CURSOR_EXPIRED -> GONE;
    };
  }

  private static int migrationStatusOf(MigrationError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case PLAN_INVALID, TARGET_NOT_RESUMABLE, BATCH_LIMIT -> UNPROCESSABLE;
      case PLAN_STALE -> PRECONDITION_FAILED;
      case ANALYSIS_STALE, TRANSITION_REFUSED -> CONFLICT;
    };
  }
}
