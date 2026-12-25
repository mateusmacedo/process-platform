package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.FakeExecutionEngine;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.ReconcileRun;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.out.engine.ClosedRuns.ClosedRun;
import dev.processplatform.run.worker.adapters.out.engine.ClosedRuns;

/**
 * A atividade do reconciliador: cada execução encerrada na janela vai ao
 * caso de uso com o workspace dela, e a que não tem workspace fica de fora.
 */
class ClosedRunsCheckTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:10:00Z"), ZoneOffset.UTC);
  private static final ReconcileWindow WINDOW = new ReconcileWindow(
      "2026-12-10T12:00:00Z", "2026-12-10T12:05:00Z", "run-reconciler-1");

  private final InMemoryRuns runs = new InMemoryRuns();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final ClosedRuns closedRuns = mock(ClosedRuns.class);
  private final ClosedRunsCheck check = new ClosedRunsCheck(closedRuns,
      new ReconcileRun(runs, engine, CLOCK));

  private static ProcessRun active(String id) {
    ProcessRef process = new ProcessRef("p-buy", 2);
    return ProcessRun.start(
        new StartRequest(WORKSPACE, new RunId(id), new CardId("c-1"),
            new BoardId("b-1"), new BindingRef("k-buy", 3), process,
            List.of(), Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(process, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("evt-" + id), CLOCK.instant()))
        .state();
  }

  @Test
  void correctsTheOpenProjectionsOfTheRunsTheEngineClosed() {
    runs.put(WORKSPACE, active("r-1"));
    ProcessRun closed = active("r-2").reconcile(new EngineState.Closed(
        Closing.Cause.CANCELLED, Optional.empty(), Optional.empty()),
        new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey("e"),
            CLOCK.instant()))
        .state();
    runs.put(WORKSPACE, closed);
    engine.describeAs(new EngineState.Closed(Closing.Cause.FAILED,
        Optional.empty(), Optional.of("A execução foi encerrada no motor.")));
    when(closedRuns.between(any(Instant.class), any(Instant.class)))
        .thenReturn(Stream.of(
            new ClosedRun("r-1", "w-1", "WORKFLOW_EXECUTION_STATUS_TERMINATED"),
            new ClosedRun("r-2", "w-1", "WORKFLOW_EXECUTION_STATUS_CANCELED"),
            new ClosedRun("r-3", null, "WORKFLOW_EXECUTION_STATUS_FAILED")));

    ReconcileReport report = check.reconcileClosed(WINDOW);

    assertEquals(new ReconcileReport(3, 1), report);
    assertEquals(Lifecycle.CLOSED,
        runs.get(WORKSPACE, new RunId("r-1")).lifecycle());
    assertEquals("run-reconciler-1", runs.contexts().get(0).correlationId());
  }

  @Test
  void eachLineOfTheRoundLeadsToTheRunAndToTheRound() {
    runs.put(WORKSPACE, active("r-1"));
    engine.describeAs(new EngineState.Closed(Closing.Cause.FAILED,
        Optional.empty(), Optional.of("A execução foi encerrada no motor.")));
    when(closedRuns.between(any(Instant.class), any(Instant.class)))
        .thenReturn(Stream.of(
            new ClosedRun("r-1", "w-1", "WORKFLOW_EXECUTION_STATUS_TERMINATED"),
            new ClosedRun("r-3", null, "WORKFLOW_EXECUTION_STATUS_FAILED")));

    try (CapturedLog log = CapturedLog.of(ClosedRunsCheck.class)) {
      check.reconcileClosed(WINDOW);

      log.assertCorrelated("Projeção aberta", "w-1", "run-reconciler-1");
      assertEquals("r-1", log.lineStartingWith("Projeção aberta")
          .getMdc(LogContext.RUN_ID));
      log.assertCorrelated("Execução encerrada no motor sem workspace", null,
          "run-reconciler-1");
      assertEquals("r-3",
          log.lineStartingWith("Execução encerrada no motor sem workspace")
              .getMdc(LogContext.RUN_ID));
      log.assertCorrelated("Reconciliação conferiu 2", null,
          "run-reconciler-1");
    }
  }
}
