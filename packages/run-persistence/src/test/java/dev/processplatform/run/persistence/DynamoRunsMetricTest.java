package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.RunClosed;

class DynamoRunsMetricTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final CommandContext CLOSE = RunSamples
      .context(Actor.system(), "evt-close");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final List<String> lines = new ArrayList<>();
  private final DynamoRuns runs = new DynamoRuns(dynamo.client,
      MockedDynamo.CONFIG, dynamo.records(),
      new MetricLines("run-worker", MockedDynamo.CLOCK, lines::add));

  @Test
  void countsTheRevisionsOfTheRunWhenItCloses() throws Exception {
    dynamo.acceptsWrites();
    RunFact closed = new RunClosed(
        RunSamples.occurrence("system", "evt-close"), "c-1", "b-1",
        "completed", Optional.empty(), Optional.empty());

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), closed),
        CLOSE));

    assertEquals(1, lines.size());
    JsonNode line = JSON.readTree(lines.get(0));
    JsonNode metric = line.path("_aws").path("CloudWatchMetrics").get(0);
    assertEquals("RunTransitions",
        metric.path("Metrics").get(0).path("Name").asText());
    assertEquals("Count", metric.path("Metrics").get(0).path("Unit").asText());
    assertEquals("run", line.path("Service").asText());
    assertEquals(RunSamples.STORED.value(),
        line.path("RunTransitions").asLong());
    assertEquals("completed", line.path("cause").asText());
  }

  @Test
  void leavesTheRunThatStaysOpenUncounted() {
    dynamo.acceptsWrites();

    await(runs.save(WORKSPACE, Change.none(RunSamples.activeRun()), CLOSE));

    assertEquals(List.of(), lines);
  }
}
