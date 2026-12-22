package dev.processplatform.task.consumer.adapters.in.queue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.WorkspaceId;

/**
 * Uma mensagem da fila de entrada do {@code task}: o evento do EventBridge,
 * com o tipo em {@code detail-type} e o envelope do ADR 0032 em
 * {@code detail}, com o corpo no formato do esquema em
 * {@code packages/contracts}.
 *
 * <p>
 * NOTE: a mudança que a mensagem causa é do sistema (ou da pessoa do
 * {@code actor}, no pedido que um serviço faz por ela), com o {@code eventId}
 * como chave e o SHA-256 do envelope como hash do pedido. O envelope é o mesmo
 * em toda reentrega e na republicação pela varredura da outbox (o {@code id}
 * e o {@code time} do EventBridge mudam), então a repetição acha o recibo e
 * não muda nada.
 */
record InboxMessage(String type, String eventId, WorkspaceId workspace,
    long aggregateVersion, String actor, String correlationId, JsonNode body,
    String hash, Optional<Instant> occurredAt) {

  static InboxMessage of(JsonNode event) {
    JsonNode detail = MessageValues.object(event, "detail");
    return new InboxMessage(MessageValues.text(event, "detail-type"),
        MessageValues.text(detail, "eventId"),
        new WorkspaceId(MessageValues.text(detail, "workspaceId")),
        MessageValues.whole(detail, "aggregateVersion"),
        MessageValues.text(detail, "actor"),
        MessageValues.text(detail, "correlationId"),
        MessageValues.object(detail, "body"), sha256(detail.toString()),
        instantOf(detail.path("occurredAt").asText("")));
  }

  /** O instante do fato, quando o envelope o traz legível. */
  private static Optional<Instant> instantOf(String text) {
    try {
      return Optional.of(Instant.parse(text));
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }

  CommandContext context() {
    return context(Actor.system());
  }

  /**
   * O contexto em nome da pessoa do {@code actor} do envelope, para o pedido
   * que um serviço faz por ela, como a conclusão pelo cartão filho.
   */
  CommandContext personContext() {
    return context(Actor.of(new PersonId(actor)));
  }

  private CommandContext context(Actor by) {
    return new CommandContext(by, new IdempotencyKey(eventId), hash,
        correlationId);
  }

  String text(String field) {
    return MessageValues.text(body, field);
  }

  /** WHY: toda JVM é obrigada a oferecer o SHA-256. */
  private static String sha256(String text) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of()
          .formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException(missing);
    }
  }
}
