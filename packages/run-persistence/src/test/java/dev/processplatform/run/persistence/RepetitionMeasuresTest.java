package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.RunFact;

/** Quantas instâncias cada repetição mandou abrir, com o modo. */
class RepetitionMeasuresTest {

  private static final CommandContext STEP = RunSamples
      .context(Actor.system(), "evt-step");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final List<String> lines = new ArrayList<>();
  private final DynamoRuns runs = new DynamoRuns(dynamo.client,
      MockedDynamo.CONFIG, dynamo.records(),
      new MetricLines("run-worker", MockedDynamo.CLOCK, lines::add));

  @Test
  void countsTheInstancesWhenTheRepetitionStarts()
      throws JsonProcessingException {
    dynamo.acceptsWrites();
    RunFact started = new RunFact.RepetitionStarted(
        RunSamples.occurrence("system", "evt-step"), "quote", "Cotar",
        "parallel", 3);

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), started),
        STEP));

    assertEquals(1, lines.size());
    JsonNode line = new ObjectMapper().readTree(lines.getFirst());
    assertEquals(3, line.path("RepetitionInstances").asInt());
    assertEquals("parallel", line.path("mode").asText());
  }

  @Test
  void countsNothingWhenTheRepetitionEnds() {
    dynamo.acceptsWrites();
    RunFact ended = new RunFact.RepetitionEnded(
        RunSamples.occurrence("system", "evt-step"), "quote", "Cotar",
        "parallel", 3, 3, 0, "all_instances");

    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), ended),
        STEP));

    assertEquals(List.of(), lines);
  }
}
