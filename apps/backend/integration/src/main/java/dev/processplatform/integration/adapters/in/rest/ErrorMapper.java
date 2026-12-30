package dev.processplatform.integration.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.rest.errors.ErrorReplies;
import dev.processplatform.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

/**
 * NOTE: traduz o erro de domínio do serviço para o status HTTP. O corpo comum e
 * a
 * falha inesperada ficam na lib rest-errors (ADR 0034).
 */
public class ErrorMapper {

  private static final int BAD_REQUEST = 400;
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;
  private static final int CONFLICT = 409;
  private static final int PRECONDITION_FAILED = 412;
  private static final int UNPROCESSABLE = 422;
  private static final int PRECONDITION_REQUIRED = 428;
  private static final int SERVICE_UNAVAILABLE = 503;

  @ServerExceptionMapper
  public Response domain(IntegrationError error, HttpHeaders headers) {
    int status = statusOf(error.code());
    if (!error.fields().isEmpty()) {
      return ErrorReplies.reply(status, error.code().value(),
          error.getMessage(), fieldsOf(error), headers);
    }
    return ErrorReplies.reply(status, error.code().value(),
        error.getMessage(), headers);
  }

  private static List<ErrorResponse.Field> fieldsOf(IntegrationError error) {
    List<ErrorResponse.Field> fields = new ArrayList<>();
    for (IntegrationError.FieldRefusal refusal : error.fields()) {
      fields.add(new ErrorResponse.Field(refusal.name(), refusal.message()));
    }
    return fields;
  }

  private static int statusOf(IntegrationError.Code code) {
    return switch (code) {
      case INVALID_INPUT -> BAD_REQUEST;
      case FORBIDDEN, WORKSPACE_DELETED -> FORBIDDEN;
      case NOT_FOUND -> NOT_FOUND;
      case PRECONDITION_FAILED -> PRECONDITION_FAILED;
      case PRECONDITION_REQUIRED -> PRECONDITION_REQUIRED;
      case IDEMPOTENCY_KEY_REUSED, DELIVERY_IN_PROGRESS,
          WEBHOOK_REMOVAL_PENDING, INBOUND_INTEGRATION_REMOVAL_PENDING ->
        CONFLICT;
      case INBOUND_INTEGRATION_INVALID, INBOUND_INTEGRATION_LIMIT_REACHED,
          INBOUND_MESSAGE_INVALID ->
        UNPROCESSABLE;
      case IDENTITY_PROVIDER_UNAVAILABLE, WORKSPACE_STATUS_UNAVAILABLE ->
        SERVICE_UNAVAILABLE;
      case WEBHOOK_INVALID, INVALID_DESTINATION, WEBHOOK_LIMIT_REACHED ->
        UNPROCESSABLE;
    };
  }
}
