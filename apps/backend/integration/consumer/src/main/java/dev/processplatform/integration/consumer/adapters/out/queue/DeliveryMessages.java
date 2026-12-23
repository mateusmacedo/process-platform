package dev.processplatform.integration.consumer.adapters.out.queue;

import java.time.Instant;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.TraceParent;

/**
 * O corpo da mensagem da fila de entregas: a entrega e a posição que a
 * tentativa
 * espera ({@code attempts} e {@code dueAt}), no mesmo formato para quem publica
 * e para quem consome.
 *
 * <p>
 * WHY: o instante vai como texto ISO-8601 em UTC, e a comparação na escrita
 * condicional é feita pelo texto gravado; por isso a mensagem leva o instante
 * exatamente como foi gravado.
 */
public final class DeliveryMessages {

  private static final ObjectMapper JSON = new ObjectMapper();

  private DeliveryMessages() {
  }

  public static String encode(DeliveryAttempt attempt) {
    ObjectNode message = JSON.createObjectNode();
    message.put("workspaceId", attempt.workspace().value());
    message.put("webhookId", attempt.webhook().value());
    message.put("deliveryId", attempt.delivery().value());
    message.put("attempts", attempt.attempts());
    message.put("dueAt", attempt.dueAt().toString());
    TraceParent.current().ifPresent(
        traceparent -> message.put(TraceParent.FIELD, traceparent));
    return message.toString();
  }

  /** O contexto de quem enfileirou a entrega, para o link do trace dela. */
  public static Optional<String> traceparentOf(String body) {
    try {
      return TraceParent.of(JSON.readTree(body));
    } catch (JsonProcessingException unreadable) {
      return Optional.empty();
    }
  }

  public static DeliveryAttempt decode(String body)
      throws JsonProcessingException {
    JsonNode message = JSON.readTree(body);
    JsonNode attempts = message.path("attempts");
    if (!attempts.isInt() || attempts.asInt() < 0) {
      throw new IllegalArgumentException("a mensagem de entrega não tem a"
          + " contagem de tentativas");
    }
    return new DeliveryAttempt(
        new WorkspaceId(message.path("workspaceId").asText("")),
        new WebhookId(message.path("webhookId").asText("")),
        new DeliveryId(message.path("deliveryId").asText("")),
        attempts.asInt(),
        Instant.parse(message.path("dueAt").asText("")));
  }
}
