package dev.processplatform.board.consumer.adapters.in.queue;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Uma mensagem da {@code board-inbox}: o id que o SQS dá a ela e o evento do
 * barramento que ela leva, com o tipo ({@code detail-type}) e o envelope
 * ({@code detail}: {@code eventId}, {@code workspaceId}, {@code correlationId},
 * a revisão do agregado que o produziu ({@code aggregateVersion}, zero quando
 * falta), o instante do fato ({@code occurredAt}, quando veio) e o corpo).
 */
public record InboxMessage(String messageId, String type, String eventId,
    String workspaceId, String correlationId, long aggregateVersion,
    Optional<Instant> occurredAt, JsonNode body, int chainDepth,
    Optional<String> automationId) {

  public InboxMessage {
    Objects.requireNonNull(messageId, "messageId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(workspaceId, "workspaceId");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(body, "body");
    Objects.requireNonNull(automationId, "automationId");
  }

  /** A mensagem sem a revisão nem o instante do fato. */
  public InboxMessage(String messageId, String type, String eventId,
      String workspaceId, String correlationId, JsonNode body) {
    this(messageId, type, eventId, workspaceId, correlationId, 0,
        Optional.empty(), body, 0, Optional.empty());
  }

  /**
   * Lê o evento do barramento no corpo da mensagem; vazio quando falta o tipo,
   * o envelope ou um campo dele, e quando a exclusão de workspace não segue o
   * contrato.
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
    if (!complete || !followsDeletionContract(type, detail)) {
      return Optional.empty();
    }
    return Optional.of(new InboxMessage(messageId, type, eventId, workspaceId,
        correlationId, Math.max(0, detail.path("aggregateVersion").asLong(0)),
        instantOf(detail.path("occurredAt").asText("")), body,
        Math.max(0, detail.path("chainDepth").asInt(0)),
        automationIdOf(detail)));
  }

  /** WHY: a exclusão não se desfaz; só vale a que segue o contrato. */
  private static boolean followsDeletionContract(String type, JsonNode detail) {
    if (!InboxCommands.WORKSPACE_DELETED.equals(type)) {
      return true;
    }
    JsonNode version = detail.path("aggregateVersion");
    return "access".equals(detail.path("origin").asText(""))
        && version.isIntegralNumber() && version.asLong() >= 1;
  }

  private static Optional<String> automationIdOf(JsonNode detail) {
    String automationId = detail.path("automationId").asText("");
    return automationId.isBlank()
        ? Optional.empty()
        : Optional.of(automationId);
  }

  private static Optional<Instant> instantOf(String text) {
    try {
      return Optional.of(Instant.parse(text));
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }

  /** O texto de um campo do corpo; vazio quando ele falta. */
  String text(String field) {
    return body.path(field).asText("");
  }

  /** Os textos de um campo do corpo que é lista; vazia quando ele falta. */
  List<String> texts(String field) {
    List<String> values = new ArrayList<>();
    body.path(field).forEach(item -> values.add(item.asText()));
    return values;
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
