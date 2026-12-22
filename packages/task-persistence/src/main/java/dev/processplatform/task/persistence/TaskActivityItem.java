package dev.processplatform.task.persistence;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.Occurrence;
import dev.processplatform.task.core.domain.model.TaskActivity;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: um registro do histórico da tarefa, na partição dela, gravado na
 * transação do fato, no padrão do histórico do cartão (ADR 0037): a chave
 * pelo instante do fato e pelo {@code eventId}, o mesmo do evento da outbox,
 * e o corpo, o mesmo que a outbox leva ({@link EventBodies}). Não expira.
 */
final class TaskActivityItem {

  private static final String EVENT_ID = "eventId";
  private static final String TYPE = "type";
  private static final String ACTOR = "actor";
  private static final String OCCURRED_AT = "occurredAt";
  private static final String CORRELATION = "correlationId";
  private static final String CAUSATION = "causationId";
  private static final String BODY = "body";

  private TaskActivityItem() {
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, TaskId task,
      TaskFact fact, String eventId, CommandContext context) {
    Occurrence occurrence = fact.occurrence();
    Instant occurredAt = Instant.parse(occurrence.occurredAt());
    Map<String, AttributeValue> item = new HashMap<>(
        TaskTable.keyOf(TaskTable.task(workspace, task),
            TaskTable.activity(occurredAt, eventId)));
    item.put(EVENT_ID, TaskTable.text(eventId));
    item.put(TYPE, TaskTable.text(fact.type()));
    item.put(ACTOR, TaskTable.text(occurrence.actor()));
    item.put(OCCURRED_AT, TaskTable.text(occurrence.occurredAt()));
    item.put(CORRELATION, TaskTable.text(context.correlationId()));
    item.put(CAUSATION, TaskTable.text(occurrence.cause()));
    item.put(BODY, TaskTable.text(EventBodies.of(fact)));
    return item;
  }

  static TaskActivity toActivity(Map<String, AttributeValue> item) {
    return new TaskActivity(item.get(EVENT_ID).s(), item.get(TYPE).s(),
        item.get(ACTOR).s(), Instant.parse(item.get(OCCURRED_AT).s()),
        item.get(CORRELATION).s(), item.get(CAUSATION).s(),
        item.get(BODY).s());
  }
}
