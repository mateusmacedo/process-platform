package dev.processplatform.integration.consumer.adapters.in.queue;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.integration.core.application.service.FanOutEvent;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;

/**
 * O evento do barramento que chega à {@code integration-inbox} (ADR 0032): o
 * tipo vem em {@code detail-type} e o envelope em {@code detail}, com o corpo
 * como objeto. Vazio quando falta um campo que o fan-out precisa.
 */
final class BusEvent {

  private BusEvent() {
  }

  static Optional<FanOutEvent.InboundEvent> of(JsonNode event) {
    String type = event.path("detail-type").asText("");
    JsonNode detail = event.path("detail");
    String eventId = detail.path("eventId").asText("");
    String workspaceId = detail.path("workspaceId").asText("");
    JsonNode body = detail.path("body");
    Optional<Instant> occurredAt = instantOf(
        detail.path("occurredAt").asText(""));
    if (type.isBlank() || eventId.isBlank() || workspaceId.isBlank()
        || !body.isObject() || occurredAt.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(new FanOutEvent.InboundEvent(eventId, type,
        new WorkspaceId(workspaceId), occurredAt.get(), body.toString()));
  }

  /** As chaves de correlação do evento, para as linhas de log dele. */
  static Map<String, String> logFieldsOf(JsonNode event) {
    JsonNode detail = event.path("detail");
    return LogContext.ofMessage(detail.path("workspaceId").asText(""),
        detail.path("correlationId").asText(""), detail.path("body"));
  }

  private static Optional<Instant> instantOf(String text) {
    try {
      return Optional.of(Instant.parse(text));
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }
}
