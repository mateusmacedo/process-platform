package dev.processplatform.assistance.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.PathExplanationUnavailable;
import dev.processplatform.idempotency.IdempotencyRefusal;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;

/** Traduz o erro do serviço no status e no corpo de erro da resposta. */
public class ErrorMapper {

  private static final Logger LOG = Logger.getLogger(ErrorMapper.class);
  private static final String SPEND_REFUSALS = "SpendRefusals";

  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final int CONFLICT = 409;
  private static final int GONE = 410;
  private static final int PRECONDITION_FAILED = 412;
  private static final int UNPROCESSABLE = 422;
  private static final int PRECONDITION_REQUIRED = 428;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int SERVICE_UNAVAILABLE = 503;

  private final MetricLines metrics = MetricLines.ofThisApplication();

  @ServerExceptionMapper
  public Response domain(AssistanceError error, HttpHeaders headers) {
    observe(error);
    int status = statusOf(error.code());
    if (!error.fields().isEmpty()) {
      return ErrorReplies.reply(status, error.code().value(),
          error.getMessage(), fieldsOf(error), headers);
    }
    return ErrorReplies.reply(status, error.code().value(),
        error.getMessage(), headers);
  }

  @ServerExceptionMapper
  public Response unexplained(PathExplanationUnavailable failure,
      HttpHeaders headers) {
    LOG.warnf("Path explanation unavailable source=board reason=%s",
        failure.getCause().getClass().getSimpleName());
    return ErrorReplies.reply(SERVICE_UNAVAILABLE, "board_unavailable",
        failure.getMessage(), headers);
  }

  @ServerExceptionMapper
  public Response repetition(IdempotencyRefusal refusal, HttpHeaders headers) {
    boolean reused = refusal.code() == IdempotencyRefusal.Code.KEY_REUSED;
    AssistanceError.Code code = reused
        ? AssistanceError.Code.IDEMPOTENCY_KEY_REUSED
        : AssistanceError.Code.INVALID_INPUT;
    return ErrorReplies.reply(statusOf(code), code.value(),
        refusal.getMessage(), headers);
  }

  private void observe(AssistanceError error) {
    if (error.code() == AssistanceError.Code.SPEND_LIMIT_REACHED) {
      metrics.count(SPEND_REFUSALS, 1, Map.of());
    }
    if (error.code() == AssistanceError.Code.QUEUE_UNAVAILABLE) {
      LOG.warnf(error.getCause(), "Suggestion queue unavailable");
    }
    if (error.code() == AssistanceError.Code.CONTEXT_UNAVAILABLE) {
      LOG.warnf("Suggestion context unavailable reason=%s",
          error.getCause().getClass().getSimpleName());
    }
  }

  private static List<ErrorResponse.Field> fieldsOf(AssistanceError error) {
    List<ErrorResponse.Field> fields = new ArrayList<>();
    for (AssistanceError.FieldRefusal refusal : error.fields()) {
      fields.add(new ErrorResponse.Field(refusal.name(), refusal.message()));
    }
    return fields;
  }

  private static int statusOf(AssistanceError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN, WORKSPACE_DELETED -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case RESOLUTION_CONFLICT, IDEMPOTENCY_KEY_REUSED, ASSISTANCE_DISABLED,
          PROVIDER_REQUIRED, SPEND_LIMIT_REACHED ->
        CONFLICT;
      case CHANGES_CURSOR_EXPIRED -> GONE;
      case PRECONDITION_FAILED, DRAFT_CHANGED -> PRECONDITION_FAILED;
      case CONTEXT_TOO_LARGE, ADVANCED_EXPRESSION -> UNPROCESSABLE;
      case PRECONDITION_REQUIRED -> PRECONDITION_REQUIRED;
      case TOO_MANY_SUGGESTIONS -> TOO_MANY_REQUESTS;
      case QUEUE_UNAVAILABLE, CONTEXT_UNAVAILABLE,
          SUGGESTION_SLOT_BUSY ->
        SERVICE_UNAVAILABLE;
    };
  }
}
