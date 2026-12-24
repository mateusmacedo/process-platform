package dev.processplatform.integration.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A mensagem que a entrada grava na outbox: o envelope do ADR 0032 e o corpo do
 * esquema do tipo, com o workspace, o destino e a integração vindos do
 * cadastro.
 *
 * <p>
 * WHY: o {@code eventId} é derivado de {@code integrationId:senderKey}. A mesma
 * chave gera o mesmo id, então a repetição bate na condição de a outbox não
 * existir ainda e não grava a mensagem duas vezes.
 */
public record InboundMessage(String eventId, String type, WorkspaceId workspace,
    String aggregateId, String requestId, Instant occurredAt,
    Map<String, String> body, Optional<Map<String, Object>> values) {

  public InboundMessage {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(aggregateId, "aggregateId");
    Objects.requireNonNull(requestId, "requestId");
    Objects.requireNonNull(occurredAt, "occurredAt");
    body = Collections.unmodifiableMap(new LinkedHashMap<>(body));
    values = values.map(
        found -> Collections.unmodifiableMap(new LinkedHashMap<>(found)));
  }

  /** A mensagem só de textos no corpo. */
  public InboundMessage(String eventId, String type, WorkspaceId workspace,
      String aggregateId, String requestId, Instant occurredAt,
      Map<String, String> body) {
    this(eventId, type, workspace, aggregateId, requestId, occurredAt, body,
        Optional.empty());
  }

  /**
   * A mensagem do pedido aceito. O remetente controla só a carga e a chave; o
   * resto sai do cadastro da integração ativa e do pedido.
   */
  public static InboundMessage of(ActiveInboundClient integration,
      SenderKey senderKey, InboundPayload payload, String requestId,
      Instant occurredAt) {
    Map<String, String> body = new LinkedHashMap<>();
    body.put("workspaceId", integration.workspace().value());
    body.put("integrationId", integration.id().value());
    body.put("integrationName", integration.name());
    body.put("senderKey", senderKey.value());
    String aggregateId = integration.id().value();
    if (payload.kind() == InboundKind.CREATE_CARD) {
      body.put("boardId", integration.target().boardId());
      body.put("columnId", integration.target().columnId());
      body.put("title", payload.fields().get("title"));
      putIfPresent(body, "description", payload.fields().get("description"));
    } else if (payload.kind() == InboundKind.PUBLISH_SIGNAL) {
      body.put("signalName", payload.fields().get("signalName"));
    } else {
      aggregateId = payload.fields().get("runId");
      body.put("runId", aggregateId);
      body.put("eventName", payload.fields().get("eventName"));
    }
    return new InboundMessage(eventIdOf(integration.id(), senderKey),
        payload.messageType(), integration.workspace(), aggregateId, requestId,
        occurredAt, body,
        payload.kind() == InboundKind.PUBLISH_SIGNAL
            ? Optional.of(payload.values())
            : Optional.empty());
  }

  /** O id determinístico da mensagem da chave de idempotência do remetente. */
  public static String eventIdOf(IntegrationId integration,
      SenderKey senderKey) {
    String name = "integration:" + integration.value() + ":"
        + senderKey.value();
    return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  private static void putIfPresent(Map<String, String> body, String name,
      String value) {
    if (value != null) {
      body.put(name, value);
    }
  }
}
