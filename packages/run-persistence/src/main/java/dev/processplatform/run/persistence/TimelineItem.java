package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: um registro da linha do tempo da execução, na partição dela, gravado
 * na transação do fato: o {@code eventId} é o mesmo do evento da outbox, e o
 * corpo, o mesmo que a outbox leva ({@link EventBodies}), menos o que só a
 * tarefa aberta mostra ({@link TaskBriefingBodies}). Não expira.
 */
final class TimelineItem {

  private static final String EVENT_ID = "eventId";
  private static final String TYPE = "type";
  private static final String ACTOR = "actor";
  private static final String OCCURRED_AT = "occurredAt";
  private static final String CORRELATION = "correlationId";
  private static final String CAUSATION = "causationId";
  private static final String BODY = "body";

  private TimelineItem() {
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, RunId run,
      RunFact fact, String eventId, Revision version, int position,
      CommandContext context) {
    Occurrence occurrence = fact.occurrence();
    Map<String, AttributeValue> item = new HashMap<>(RunTable.keyOf(
        RunTable.run(workspace, run), RunTable.timeline(version, position)));
    item.put(EVENT_ID, RunTable.text(eventId));
    item.put(TYPE, RunTable.text(fact.type()));
    item.put(ACTOR, RunTable.text(occurrence.actor()));
    item.put(OCCURRED_AT, RunTable.text(occurrence.occurredAt()));
    item.put(CORRELATION, RunTable.text(context.correlationId()));
    item.put(CAUSATION, RunTable.text(occurrence.cause()));
    item.put(BODY, RunTable.text(TaskBriefingBodies.forTimeline(fact)));
    return item;
  }

  static TimelineEntry toEntry(Map<String, AttributeValue> item) {
    return new TimelineEntry(item.get(EVENT_ID).s(), item.get(TYPE).s(),
        item.get(ACTOR).s(), Instant.parse(item.get(OCCURRED_AT).s()),
        item.get(CORRELATION).s(), item.get(CAUSATION).s(),
        item.get(BODY).s());
  }
}
