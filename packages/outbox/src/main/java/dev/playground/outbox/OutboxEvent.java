package dev.playground.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Objects;
import java.util.Optional;

/**
 * O evento no envelope do ADR 0032: identificador, tipo com a versão do
 * esquema, workspace, agregado e a revisão dele, autor, correlação, causa,
 * serviço de origem, instante e o corpo, que a outbox guarda como o texto JSON
 * do fato.
 */
public record OutboxEvent(String eventId, String type, String workspaceId,
    String aggregateId, long aggregateVersion, String actor,
    String correlationId, String causationId, String origin,
    String occurredAt, String body) {

  private static final ObjectMapper JSON = new ObjectMapper();

  public OutboxEvent {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(workspaceId, "workspaceId");
    Objects.requireNonNull(aggregateId, "aggregateId");
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(causationId, "causationId");
    Objects.requireNonNull(origin, "origin");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(body, "body");
  }

  /**
   * A mensagem publicada: o envelope com o corpo como objeto, vazia quando o
   * corpo gravado não é um objeto JSON.
   */
  public Optional<ObjectNode> message() {
    Optional<ObjectNode> parsed = bodyObject();
    if (parsed.isEmpty()) {
      return Optional.empty();
    }
    ObjectNode message = JSON.createObjectNode();
    message.put("eventId", eventId);
    message.put("type", type);
    message.put("workspaceId", workspaceId);
    message.put("aggregateId", aggregateId);
    message.put("aggregateVersion", aggregateVersion);
    message.put("actor", actor);
    message.put("correlationId", correlationId);
    message.put("causationId", causationId);
    message.put("origin", origin);
    message.put("occurredAt", occurredAt);
    message.set("body", parsed.get());
    return Optional.of(message);
  }

  private Optional<ObjectNode> bodyObject() {
    try {
      JsonNode parsed = JSON.readTree(body);
      if (parsed instanceof ObjectNode object) {
        return Optional.of(object);
      }
      return Optional.empty();
    } catch (JsonProcessingException malformed) {
      return Optional.empty();
    }
  }
}
