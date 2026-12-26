package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import io.smallrye.mutiny.Uni;

class DynamoTasksMetricTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final CommandContext DECIDE = TaskSamples
      .context(Actor.system(), "k-decide");
  private static final TaskFact DECIDED = new TaskDecided(
      TaskSamples.occurrence("p-ana", "k-decide"), "r-1", "token-1",
      "approve", "choose", List.of("x-ok"), Map.of(), Optional.empty(),
      Optional.empty());

  private static final CommandContext DISPATCH = TaskSamples
      .context(Actor.system(), "evt-dispatch");
  private static final TaskFact OPENED = new TaskOpened(
      TaskSamples.occurrence("system", "evt-dispatch"), "r-1", "token-1",
      "c-1", "b-1", "p-buy", 2, "approve", "Aprovar");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final List<String> lines = new ArrayList<>();
  private final DynamoTasks tasks = new DynamoTasks(dynamo.client,
      MockedDynamo.CONFIG, dynamo.records(),
      new MetricLines("task", MockedDynamo.CLOCK, lines::add));

  @Test
  void measuresTheHumanWaitFromTheOpeningToTheDecision() throws Exception {
    dynamo.acceptsWrites();

    await(tasks.save(WORKSPACE, Change.of(TaskSamples.decidedTask(), DECIDED),
        DECIDE));

    assertEquals(1, lines.size());
    JsonNode line = JSON.readTree(lines.get(0));
    JsonNode metric = line.path("_aws").path("CloudWatchMetrics").get(0);
    assertEquals("HumanWaitTime",
        metric.path("Metrics").get(0).path("Name").asText());
    assertEquals("Milliseconds",
        metric.path("Metrics").get(0).path("Unit").asText());
    assertEquals("task", line.path("Service").asText());
    assertEquals(Duration.between(TaskSamples.OPENED,
        Instant.parse("2026-12-10T11:00:00Z")).toMillis(),
        line.path("HumanWaitTime").asLong());
    assertEquals("APPROVAL", line.path("stepKind").asText());
  }

  private long unassignedIn(TaskCandidates candidates) throws Exception {
    lines.clear();
    HumanTask task = TaskSamples.revised(
        TaskSamples.claimedTask(TaskSamples.TASK, candidates, 0),
        Revision.unsaved());
    await(tasks.create(WORKSPACE, Change.of(task, OPENED), ProcessData.NONE,
        RunStatus.unknown(TaskSamples.RUN), DISPATCH));

    assertEquals(1, lines.size());
    JsonNode line = JSON.readTree(lines.get(0));
    JsonNode metric = line.path("_aws").path("CloudWatchMetrics").get(0)
        .path("Metrics").get(0);
    assertEquals("UnassignedTasks", metric.path("Name").asText());
    assertEquals("Count", metric.path("Unit").asText());
    assertEquals("APPROVAL", line.path("stepKind").asText());
    assertTrue(line.has("UnassignedTasks"));
    return line.path("UnassignedTasks").asLong();
  }

  @Test
  void countsTheTaskCreatedForNobody() throws Exception {
    dynamo.acceptsWrites();

    assertEquals(1, unassignedIn(TaskCandidates.nobody()));
    assertEquals(0, unassignedIn(TaskCandidates.anyone()));
    assertEquals(0, unassignedIn(TaskCandidates
        .of(TaskAssignee.person(new PersonId("p-ana")))));
  }

  @Test
  void leavesUnmeasuredTheTaskItCouldNotCreate() {
    dynamo.refusesWrites(MockedDynamo.canceled(MockedDynamo.CONDITION_FAILED,
        MockedDynamo.NONE, MockedDynamo.NONE, MockedDynamo.NONE));
    Uni<HumanTask> creation = tasks.create(WORKSPACE,
        Change.of(TaskSamples.openTask(), OPENED), ProcessData.NONE,
        RunStatus.unknown(TaskSamples.RUN), DISPATCH);

    assertThrows(TaskError.class, () -> await(creation));

    assertEquals(List.of(), lines);
  }

  @Test
  void leavesUnmeasuredTheSaveWithoutADecision() {
    dynamo.acceptsWrites();

    await(tasks.save(WORKSPACE, Change.none(TaskSamples.openTask()), DECIDE));
    await(tasks.save(WORKSPACE, Change.of(TaskSamples.openTask(), DECIDED),
        DECIDE));

    assertEquals(List.of(), lines);
  }
}
