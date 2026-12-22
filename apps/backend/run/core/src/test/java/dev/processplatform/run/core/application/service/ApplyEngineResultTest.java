package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.context;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.RunPaused;
import dev.processplatform.run.core.domain.model.RunFact.RunResumed;

class ApplyEngineResultTest {

  private final InMemoryRuns runs = new InMemoryRuns();
  private final ApplyEngineResult applyEngineResult = new ApplyEngineResult(
      runs, CLOCK);

  @BeforeEach
  void storeTheRun() {
    runs.put(WORKSPACE, activeRun());
  }

  private ProcessRun apply(EngineState state, String event) {
    return await(applyEngineResult.execute(new ApplyEngineResult.Command(
        WORKSPACE, RUN, state, context(Actor.system(), event))));
  }

  @Test
  void pausesAndResumesAsTheEngineReports() {
    ProcessRun paused = apply(new EngineState.Paused(), "evt-paused");
    ProcessRun resumed = apply(new EngineState.Running(), "evt-resumed");

    assertEquals(Lifecycle.PAUSED, paused.lifecycle());
    assertEquals(Lifecycle.ACTIVE, resumed.lifecycle());
    assertEquals(List.of(new RunPaused(occurrence("system", "evt-paused")),
        new RunResumed(occurrence("system", "evt-resumed"))), runs.facts());
  }

  @Test
  void closesAsTheEngineReports() {
    ProcessRun closed = apply(new EngineState.Closed(Closing.Cause.FAILED,
        Optional.empty(), Optional.of("Sem conexão")), "evt-failed");

    assertTrue(closed.isClosed());
    assertEquals(List.of("run.closed.v1"),
        runs.facts().stream().map(RunFact::type).toList());
  }

  @Test
  void theStateTheRunAlreadyHasWritesNothing() {
    apply(new EngineState.Running(), "evt-running");

    assertEquals(0, runs.writes());
  }
}
