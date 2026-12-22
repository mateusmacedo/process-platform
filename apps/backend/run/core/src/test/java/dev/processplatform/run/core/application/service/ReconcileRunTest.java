package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/**
 * O reconciliador: a execução que o motor encerrou e a projeção ainda tem
 * aberta é encerrada como o motor a descreve, uma vez.
 */
class ReconcileRunTest {

  private static final EngineState.Closed TERMINATED = new EngineState.Closed(
      Closing.Cause.FAILED, Optional.empty(),
      Optional.of("A execução foi encerrada no motor."));

  private final InMemoryRuns runs = new InMemoryRuns();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final ReconcileRun reconcileRun = new ReconcileRun(runs, engine,
      CLOCK);

  private boolean reconcile(WorkspaceId workspace) {
    return await(reconcileRun
        .execute(new ReconcileRun.Command(workspace, RUN, "reconcile-1")));
  }

  @Test
  void closesTheProjectionOfARunTheEngineClosed() {
    runs.put(WORKSPACE, activeRun());
    engine.describeAs(TERMINATED);

    boolean corrected = reconcile(WORKSPACE);

    ProcessRun closed = runs.get(WORKSPACE, RUN);
    assertTrue(corrected);
    assertEquals(Lifecycle.CLOSED, closed.lifecycle());
    assertEquals(Closing.Cause.FAILED, closed.closing().orElseThrow().cause());
    RunFact.RunClosed fact = (RunFact.RunClosed) runs.facts().get(0);
    assertEquals("system", fact.occurrence().actor());
    assertEquals("r-1/reconciled", fact.occurrence().cause());
    assertEquals(Optional.of("A execução foi encerrada no motor."),
        fact.reason());
    assertEquals("r-1/reconciled", runs.contexts().get(0).key().value());
    assertEquals("reconcile-1", runs.contexts().get(0).correlationId());
  }

  @Test
  void aRunAlreadyClosedInTheProjectionIsNotAskedToTheEngine() {
    ProcessRun closed = activeRun().reconcile(TERMINATED, bySystem("evt-x"))
        .state();
    runs.put(WORKSPACE, closed);

    assertFalse(reconcile(WORKSPACE));
    assertEquals(List.of(), engine.calls());
    assertEquals(0, runs.writes());
  }

  @Test
  void aRunMigratedAwayIsNotClosedAsFailedWhenTheEngineTerminatesIt() {
    ProcessRun migrated = activeRun()
        .reconcile(new EngineState.Paused(), bySystem("evt-paused")).state()
        .requestMigration(byAna("k-migrate")).state()
        .closeMigrated(new RunId("run-new"), 2,
            new ActivationId("act-1"), Actor.system(), "mig-1",
            bySystem("evt-migrated"))
        .state();
    runs.put(WORKSPACE, migrated);
    engine.describeAs(TERMINATED);

    assertFalse(reconcile(WORKSPACE));
    assertEquals(List.of(), engine.calls());
    assertEquals(0, runs.writes());
  }

  @Test
  void aRunThatIsNotInTheWorkspaceOfTheEngineIsLeftAlone() {
    runs.put(new WorkspaceId("w-2"), activeRun());
    engine.describeAs(TERMINATED);

    assertFalse(reconcile(WORKSPACE));
    assertEquals(0, runs.writes());
  }

  @Test
  void aRunStillOpenInTheEngineIsLeftToTheWorkflow() {
    runs.put(WORKSPACE, activeRun());
    engine.describeAs(new EngineState.Paused());

    assertFalse(reconcile(WORKSPACE));
    assertEquals(List.of("describe r-1"), engine.calls());
    assertEquals(Lifecycle.ACTIVE, runs.get(WORKSPACE, RUN).lifecycle());
  }

  @Test
  void aRunTheWorkflowClosedMeanwhileIsNotWrittenAgain() {
    runs.put(WORKSPACE, activeRun());
    engine.describeAs(TERMINATED);
    runs.interfere(() -> {
      runs.put(WORKSPACE, runs.get(WORKSPACE, RUN)
          .reconcile(TERMINATED, bySystem("evt-workflow")).state());
      runs.touch(WORKSPACE, RUN);
    });

    assertFalse(reconcile(WORKSPACE));
    assertEquals(1, runs.writes());
  }
}
