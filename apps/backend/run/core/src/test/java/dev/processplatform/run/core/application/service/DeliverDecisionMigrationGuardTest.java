package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.RunSamples;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.TaskId;

class DeliverDecisionMigrationGuardTest {

  @Test
  void refusesADecisionWhileTheRunIsBeingMigrated() {
    InMemoryRuns runs = new InMemoryRuns();
    ProcessRun paused = RunSamples.activeRun()
        .reconcile(new EngineState.Paused(), bySystem()).state();
    ProcessRun migrating = paused.requestMigration(bySystem()).state();
    runs.put(RunSamples.WORKSPACE, migrating);
    DeliverDecision deliver = new DeliverDecision(runs,
        new InMemoryRunTimeline(), new FakeExecutionEngine(),
        RunSamples.CLOCK);

    RunError refused = assertThrows(RunError.class, () -> deliver.execute(
        new DeliverDecision.Command(RunSamples.WORKSPACE, RunSamples.RUN,
            decision(), context()))
        .await().indefinitely());

    assertEquals(RunError.Code.MIGRATION_IN_PROGRESS, refused.code());
  }

  private static Authorship bySystem() {
    return new Authorship(RunSamples.WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-guard"), RunSamples.NOW);
  }

  private static CommandContext context() {
    return new CommandContext(Actor.of(RunSamples.BRUNO),
        new IdempotencyKey("evt-decision"), "hash", "corr-1");
  }

  private static Decision decision() {
    return new Decision(TaskId.of(RunSamples.RUN, new ActivationId("act-1")),
        new ActivationId("act-1"), "aprovar", Decision.Action.COMPLETE,
        List.of("ok"), Map.of(), Optional.empty(), Optional.empty(),
        Actor.of(RunSamples.BRUNO));
  }
}
