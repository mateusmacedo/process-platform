package dev.processplatform.outbox;

import java.util.Objects;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * O evento no envelope do ADR 0032: identificador, tipo com a versão do
 * esquema, workspace, agregado e a revisão dele, autor, correlação, causa,
 * serviço de origem, instante e o corpo, que a outbox guarda como o texto JSON
 * do fato.
 */
// WHY: profundidade e automação são opcionais para cortar o laço entre
// automações (ADR 0047) e entre processos que se iniciam por evento. Toda
// automação tem profundidade; a cadeia que só passou por eventos de outra
// execução tem profundidade e nenhuma automação.
public record OutboxEvent(String eventId, String type, String workspaceId,
    String aggregateId, long aggregateVersion, String actor,
    String correlationId, String causationId, String origin,
    String occurredAt, String body, int chainDepth, String automationId) {

  private static final ObjectMapper JSON = new ObjectMapper();

  /** O evento de uma pessoa: profundidade 0 e sem automação. */
  public OutboxEvent(String eventId, String type, String workspaceId,
      String aggregateId, long aggregateVersion, String actor,
      String correlationId, String causationId, String origin,
      String occurredAt, String body) {
    this(eventId, type, workspaceId, aggregateId, aggregateVersion, actor,
        correlationId, causationId, origin, occurredAt, body, 0, null);
  }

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
    if (chainDepth < 0) {
      throw new IllegalArgumentException("chainDepth não pode ser negativo");
    }
    if (automationId != null && automationId.isBlank()) {
      throw new IllegalArgumentException("automationId não pode ser vazio");
    }
    if (automationId != null && chainDepth == 0) {
      throw new IllegalArgumentException(
          "automationId pede profundidade maior que 0");
    }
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
    message.put("chainDepth", chainDepth);
    if (automationId != null) {
      message.put("automationId", automationId);
    }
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
