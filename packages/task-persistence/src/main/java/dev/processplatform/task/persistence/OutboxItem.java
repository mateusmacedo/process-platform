package dev.processplatform.task.persistence;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.Occurrence;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: um evento da outbox no envelope do ADR 0032, com o autor e a causa do
 * próprio fato, na forma de item da lib {@code outbox}: a mensagem que
 * espera publicação leva as chaves do {@code gsi3}, que o publicador tira ao
 * marcar o envio. No registro de mudanças do workspace (ADR 0045), cada fato
 * muda a tarefa, com o escopo dela: a tarefa, a execução e o cartão.
 */
final class OutboxItem {

  static final String ORIGIN = "task";
  static final String RESOURCE_TYPE = "task";
  private static final Messages MESSAGES = Messages.withSchemas();

  /**
   * NOTE: o item vence pelo TTL da tabela 7 dias depois de gravado, a
   * retenção do registro de mudanças do workspace (ADR 0045).
   */
  static final Duration LIFETIME = Duration.ofDays(7);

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
      ChangeLog.Entry change) {
    Occurrence occurrence = fact.occurrence();
    OutboxEvent event = new OutboxEvent(eventId, fact.type(),
        occurrence.workspaceId(), occurrence.aggregateId(), version.value(),
        occurrence.actor(), context.correlationId(), occurrence.cause(),
        ORIGIN, occurrence.occurredAt(), EventBodies.of(fact));
    return dev.processplatform.outbox.OutboxItem.of(workspace.value(), event,
        now,
        now.plus(LIFETIME), MESSAGES, change);
  }

  /** O que cada fato da tarefa muda no registro de mudanças. */
  static ChangeLog.Entry changeOf(HumanTask task) {
    return new ChangeLog.Entry(RESOURCE_TYPE,
        ChangeLog.Scope.NONE.withTask(task.id().value())
            .withRun(task.run().value()).withCard(task.card().value()));
  }
}
