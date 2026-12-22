package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;

class DynamoTasksMetricTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final CommandContext DECIDE = TaskSamples
      .context(Actor.system(), "k-decide");
  private static final TaskFact DECIDED = new TaskDecided(
      TaskSamples.occurrence("p-ana", "k-decide"), "r-1", "token-1",
      "approve", "choose", List.of("x-ok"), Map.of(), Optional.empty(),
      Optional.empty());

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

  @Test
  void leavesUnmeasuredTheSaveWithoutADecision() {
    dynamo.acceptsWrites();

    await(tasks.save(WORKSPACE, Change.none(TaskSamples.openTask()), DECIDE));
    await(tasks.save(WORKSPACE, Change.of(TaskSamples.openTask(), DECIDED),
        DECIDE));

    assertEquals(List.of(), lines);
  }
}
