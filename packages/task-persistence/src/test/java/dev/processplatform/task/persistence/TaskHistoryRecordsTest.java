package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.STORED;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.Occurrence;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskFact.TaskBlocked;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClosed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskExpired;
import dev.processplatform.task.core.domain.model.TaskFact.TaskInherited;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskPrioritized;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReleased;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReopened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskSuperseded;
import dev.processplatform.task.core.domain.model.TaskFact.TaskUnclaimed;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;

class TaskHistoryRecordsTest {

  private static final Occurrence BY_ANA = TaskSamples.occurrence("p-ana",
      "k-1");
  private static final CommandContext CONTEXT = TaskSamples
      .context(Actor.system(), "k-1");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTasks tasks = dynamo.tasks();

  static Stream<TaskFact> everyFactOfTheTask() {
    return Stream.of(
        new TaskOpened(BY_ANA, "r-1", "token-1", "c-1", "b-1", "p-buy", 2,
            "approve", "Aprovar"),
        new TaskDecided(BY_ANA, "r-1", "token-1", "approve", "choose",
            List.of("x-ok"), Map.of(), Optional.of("Conferido."),
            Optional.empty()),
        new TaskBlocked(BY_ANA, 7), new TaskReleased(BY_ANA, 8),
        new TaskReopened(BY_ANA, "blocked", "run_paused", Optional.empty()),
        new TaskSuperseded(BY_ANA, "run_closed"), new TaskClosed(BY_ANA),
        new TaskClaimed(BY_ANA), new TaskUnclaimed(BY_ANA),
        new TaskAssigned(BY_ANA, List.of("GROUP#g-legal", "ROLE#role-buyers"),
            List.of()),
        new TaskExpired(BY_ANA),
        new TaskInherited(BY_ANA, "r-0.token-1", List.of("ANYONE"), 1),
        new TaskPrioritized(BY_ANA, 1));
  }

  private List<Put> saved(TaskFact... facts) {
    dynamo.answersByPartition(Map.of());
    dynamo.acceptsWrites();
    await(tasks.save(WORKSPACE,
        new Change<>(TaskSamples.openTask(), List.of(facts)), CONTEXT));
    return dynamo.puts();
  }

  @Test
  void coversTheThirteenFactsOfTheTask() {
    assertEquals(13, everyFactOfTheTask().map(TaskFact::type).distinct()
        .count());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("everyFactOfTheTask")
  void writesTheHistoryOfEachFactWithTheEventOfTheOutbox(TaskFact fact) {
    List<Put> puts = saved(fact);

    Map<String, AttributeValue> event = puts.get(2).item();
    Put history = puts.get(3);
    Map<String, AttributeValue> item = history.item();
    String eventId = event.get("eventId").s();
    assertEquals("WS#w-1#TASK#r-1.token-1", item.get("pk").s());
    assertEquals("ACTIVITY#2026-12-10T12:00:00.000000000Z#" + eventId,
        item.get("sk").s());
    assertEquals(eventId, item.get("eventId").s());
    assertEquals(fact.type(), item.get("type").s());
    assertEquals("p-ana", item.get("actor").s());
    assertEquals("2026-12-10T12:00:00Z", item.get("occurredAt").s());
    assertEquals(event.get("correlationId"), item.get("correlationId"));
    assertEquals("k-1", item.get("causationId").s());
    assertEquals(event.get("body"), item.get("body"));
    assertFalse(item.containsKey("expiresAt"));
    assertEquals("attribute_not_exists(pk)", history.conditionExpression());
  }

  @Test
  void writesTheOutboxOfEveryFactBeforeTheirHistory() {
    List<Put> puts = saved(new TaskClaimed(BY_ANA),
        new TaskAssigned(BY_ANA, List.of("PERSON#p-ana"), List.of()));

    assertEquals(List.of("EVENT", "EVENT"),
        List.of(puts.get(2).item().get("sk").s(),
            puts.get(3).item().get("sk").s()));
    assertEquals(puts.get(2).item().get("eventId"),
        puts.get(4).item().get("eventId"));
    assertEquals(puts.get(3).item().get("eventId"),
        puts.get(5).item().get("eventId"));
    assertEquals(OutboxItem.eventId(WORKSPACE, "r-1.token-1", STORED, 1),
        puts.get(5).item().get("eventId").s());
  }

  @Test
  void indexesTheEventInTheChangeLogWithTheTaskItsRunAndItsCard() {
    Map<String, AttributeValue> event = saved(new TaskClaimed(BY_ANA)).get(2)
        .item();

    assertEquals("WS#w-1#CHANGES", event.get("gsi5pk").s());
    assertEquals("2026-12-10T12:00:00.000000000Z#"
        + event.get("eventId").s(), event.get("gsi5sk").s());
    assertEquals("task", event.get("resourceType").s());
    assertEquals("r-1.token-1", event.get("scopeTaskId").s());
    assertEquals("r-1", event.get("scopeRunId").s());
    assertEquals("c-1", event.get("scopeCardId").s());
    assertFalse(event.containsKey("scopeBoardId"));
  }
}
