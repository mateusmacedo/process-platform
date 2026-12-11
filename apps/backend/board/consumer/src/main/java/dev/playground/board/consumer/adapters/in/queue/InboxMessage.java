package dev.playground.board.consumer.adapters.in.queue;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma mensagem da {@code board-inbox}: o id que o SQS dá a ela e o evento do
 * barramento que ela leva, com o tipo ({@code detail-type}) e o envelope
 * ({@code detail}: {@code eventId}, {@code workspaceId}, {@code correlationId}
 * e o corpo).
 */
public record InboxMessage(String messageId, String type, String eventId,
    String workspaceId, String correlationId, JsonNode body) {

  public InboxMessage {
    Objects.requireNonNull(messageId, "messageId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(workspaceId, "workspaceId");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(body, "body");
  }

  /**
   * Lê o evento do barramento no corpo da mensagem; vazio quando falta o tipo,
   * o envelope ou um campo dele.
   */
  static Optional<InboxMessage> of(String messageId, JsonNode event) {
    String type = event.path("detail-type").asText("");
    JsonNode detail = event.path("detail");
    String eventId = detail.path("eventId").asText("");
    String workspaceId = detail.path("workspaceId").asText("");
    String correlationId = detail.path("correlationId").asText("");
    JsonNode body = detail.path("body");
    boolean complete = !type.isBlank() && !eventId.isBlank()
        && !workspaceId.isBlank() && !correlationId.isBlank()
        && body.isObject();
    if (!complete) {
      return Optional.empty();
    }
    return Optional.of(new InboxMessage(messageId, type, eventId, workspaceId,
        correlationId, body));
  }

  /** O texto de um campo do corpo; vazio quando ele falta. */
  String text(String field) {
    return body.path(field).asText("");
  }

  /** O booleano de um campo do corpo; {@code absent} quando ele falta. */
  boolean flag(String field, boolean absent) {
    JsonNode value = body.path(field);
    if (!value.isBoolean()) {
      return absent;
    }
    return value.asBoolean();
  }
}
