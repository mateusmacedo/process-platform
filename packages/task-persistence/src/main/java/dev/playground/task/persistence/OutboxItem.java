package dev.playground.task.persistence;

import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.Occurrence;
import dev.playground.task.core.domain.model.Revision;
import dev.playground.task.core.domain.model.TaskFact;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.outbox.Messages;
import dev.playground.outbox.OutboxEvent;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: um evento da outbox no envelope do ADR 0032, com o autor e a causa do
 * próprio fato, na forma de item da lib {@code outbox}: a mensagem que
 * espera publicação leva as chaves do {@code gsi3}, que o publicador tira ao
 * marcar o envio.
 */
final class OutboxItem {

  static final String ORIGIN = "task";
  private static final Messages MESSAGES = Messages.withSchemas();

  private OutboxItem() {
  }

  /**
   * WHY: o id é determinístico, como o do {@code run} (ADR 0040): a revisão
   * só é gravada uma vez, então serviço, agregado, revisão e posição do fato
   * não se repetem, e a mesma gravação tentada de novo gera o mesmo evento.
   */
  static String eventId(WorkspaceId workspace, String aggregateId,
      Revision version, int position) {
    String name = String.join(TaskTable.SEPARATOR, ORIGIN, workspace.value(),
        aggregateId, Long.toString(version.value()),
        Integer.toString(position));
    return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, TaskFact fact,
      String eventId, Revision version, CommandContext context, Instant now,
      Instant expiresAt) {
    Occurrence occurrence = fact.occurrence();
    OutboxEvent event = new OutboxEvent(eventId, fact.type(),
        occurrence.workspaceId(), occurrence.aggregateId(), version.value(),
        occurrence.actor(), context.correlationId(), occurrence.cause(),
        ORIGIN, occurrence.occurredAt(), EventBodies.of(fact));
    return dev.playground.outbox.OutboxItem.of(workspace.value(), event, now,
        expiresAt, MESSAGES);
  }
}
