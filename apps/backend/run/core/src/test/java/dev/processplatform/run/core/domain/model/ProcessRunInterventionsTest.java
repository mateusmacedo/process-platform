package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.ANA;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.EngineState.Closed;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.EngineState.Running;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.RunFact.CancellationRequested;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import dev.processplatform.run.core.domain.model.RunFact.ResumeRequested;
import dev.processplatform.run.core.domain.model.RunFact.RunClosed;
import dev.processplatform.run.core.domain.model.RunFact.RunPaused;
import dev.processplatform.run.core.domain.model.RunFact.RunResumed;

class ProcessRunInterventionsTest {

  private static final Optional<String> CHECK = Optional.of("Conferir nota");
  private static final Closed FAILED = new Closed(Closing.Cause.FAILED,
      Optional.empty(), Optional.of("Atividade quebrou"));

  private static ProcessRun pausePending() {
    return activeRun().requestPause(CHECK, byAna("k-pause")).state();
  }

  private static ProcessRun paused() {
    return pausePending().reconcile(new Paused(), bySystem("evt-paused"))
        .state();
  }

  private static ProcessRun cancelling() {
    return activeRun()
        .requestCancellation(Optional.of("Desistiu"), byAna("k-cancel"))
        .state();
  }

  private static ProcessRun closed() {
    return activeRun().reconcile(FAILED, bySystem("evt-fail")).state();
  }

  @Test
  void cancellingPutsTheRunInCancellationWithWhoAskedAndWhy() {
    Change<ProcessRun> cancel = activeRun()
        .requestCancellation(Optional.of("Desistiu"), byAna("k-cancel"));

    ProcessRun run = cancel.state();
    assertEquals(Lifecycle.CANCELLING, run.lifecycle());
    assertTrue(run.awaits(Kind.CANCEL));
    assertEquals(Optional.of(new Intervention(Kind.CANCEL, Actor.of(ANA),
        Optional.of("Desistiu"), new IdempotencyKey("k-cancel"), NOW)),
        run.pending());
    assertEquals(List.of(new CancellationRequested(
        occurrence("p-ana", "k-cancel"), Optional.of("Desistiu"))),
        cancel.facts());
  }

  @Test
  void aPausedRunCanBeCancelledAndASecondCancellationChangesNothing() {
    Change<ProcessRun> cancel = paused().requestCancellation(Optional.empty(),
        byAna("k-cancel"));

    assertEquals(Lifecycle.CANCELLING, cancel.state().lifecycle());
    assertTrue(cancelling()
        .requestCancellation(Optional.empty(), byAna("k-again")).isEmpty());
  }

  @Test
  void aClosedRunRefusesTheCancellation() {
    assertRefused(Code.RUN_CLOSED, () -> closed()
        .requestCancellation(Optional.empty(), byAna("k-cancel")));
  }

  @Test
  void pausingKeepsTheRunActiveUntilTheEnginePauses() {
    Change<ProcessRun> pause = activeRun().requestPause(CHECK,
        byAna("k-pause"));

    assertEquals(Lifecycle.ACTIVE, pause.state().lifecycle());
    assertTrue(pause.state().awaits(Kind.PAUSE));
    assertFalse(pause.state().awaits(Kind.RESUME));
    assertEquals(List.of(
        new PauseRequested(occurrence("p-ana", "k-pause"), CHECK)),
        pause.facts());
    assertTrue(pausePending().requestPause(Optional.empty(), byAna("k-again"))
        .isEmpty());
  }

  @Test
  void pausingIsRefusedByAPausedClosingOrClosedRun() {
    assertRefused(Code.RUN_PAUSED,
        () -> paused().requestPause(CHECK, byAna("k-pause")));
    assertRefused(Code.RUN_CLOSED,
        () -> cancelling().requestPause(CHECK, byAna("k-pause")));
    assertRefused(Code.RUN_CLOSED,
        () -> closed().requestPause(CHECK, byAna("k-pause")));
  }

  @Test
  void resumingKeepsTheRunPausedUntilTheEngineResumes() {
    Change<ProcessRun> resume = paused().requestResumption(Optional.empty(),
        byAna("k-resume"));

    assertEquals(Lifecycle.PAUSED, resume.state().lifecycle());
    assertTrue(resume.state().awaits(Kind.RESUME));
    assertEquals(List.of(new ResumeRequested(
        occurrence("p-ana", "k-resume"), Optional.empty())), resume.facts());
    assertTrue(resume.state()
        .requestResumption(Optional.empty(), byAna("k-again")).isEmpty());
  }

  @Test
  void resumingIsRefusedByAnActiveClosingOrClosedRun() {
    assertRefused(Code.RUN_NOT_PAUSED, () -> pausePending()
        .requestResumption(Optional.empty(), byAna("k-resume")));
    assertRefused(Code.RUN_CLOSED, () -> cancelling()
        .requestResumption(Optional.empty(), byAna("k-resume")));
    assertRefused(Code.RUN_CLOSED, () -> closed()
        .requestResumption(Optional.empty(), byAna("k-resume")));
  }

  @Test
  void theEnginePausingSignsTheFactWithWhoAskedForThePause() {
    Change<ProcessRun> engine = pausePending().reconcile(new Paused(),
        bySystem("evt-paused"));

    assertEquals(Lifecycle.PAUSED, engine.state().lifecycle());
    assertEquals(Optional.empty(), engine.state().pending());
    assertEquals(List.of(new RunPaused(occurrence("p-ana", "k-pause"))),
        engine.facts());
  }

  @Test
  void aPauseNobodyAskedForIsSignedByWhoReportedIt() {
    Change<ProcessRun> engine = activeRun().reconcile(new Paused(),
        bySystem("evt-paused"));

    assertEquals(List.of(new RunPaused(occurrence("system", "evt-paused"))),
        engine.facts());
  }

  @Test
  void theEnginePausingAPausedClosingOrClosedRunChangesNothing() {
    assertTrue(paused().reconcile(new Paused(), bySystem("e")).isEmpty());
    assertTrue(cancelling().reconcile(new Paused(), bySystem("e")).isEmpty());
    assertTrue(closed().reconcile(new Paused(), bySystem("e")).isEmpty());
  }

  @Test
  void theEngineRunningAPausedRunIsTheResumption() {
    ProcessRun resumePending = paused()
        .requestResumption(Optional.empty(), byAna("k-resume")).state();

    Change<ProcessRun> engine = resumePending.reconcile(new Running(),
        bySystem("evt-resumed"));

    assertEquals(Lifecycle.ACTIVE, engine.state().lifecycle());
    assertEquals(Optional.empty(), engine.state().pending());
    assertEquals(List.of(new RunResumed(occurrence("p-ana", "k-resume"))),
        engine.facts());
  }

  @Test
  void theEngineRunningAnActiveRunChangesNothing() {
    assertTrue(
        pausePending().reconcile(new Running(), bySystem("e")).isEmpty());
  }

  @Test
  void theEngineCancellingSignsTheClosingWithTheCancellerAndTheirReason() {
    Closed cancelled = new Closed(Closing.Cause.CANCELLED, Optional.empty(),
        Optional.empty());

    Change<ProcessRun> engine = cancelling().reconcile(cancelled,
        bySystem("evt-closed"));

    assertTrue(engine.state().isClosed());
    assertEquals(Optional.empty(), engine.state().pending());
    assertEquals(Optional.of("Desistiu"),
        engine.state().closing().orElseThrow().reason());
    assertEquals(List.of(new RunClosed(occurrence("p-ana", "k-cancel"), "c-1",
        "b-1", "cancelled", Optional.empty(), Optional.of("Desistiu"))),
        engine.facts());
  }

  @Test
  void theReasonOfTheEngineWinsOverTheReasonOfTheRequest() {
    Closed cancelled = new Closed(Closing.Cause.CANCELLED, Optional.empty(),
        Optional.of("Cancelado pelo motor"));

    Change<ProcessRun> engine = cancelling().reconcile(cancelled,
        bySystem("evt-closed"));

    assertEquals(Optional.of("Cancelado pelo motor"),
        engine.state().closing().orElseThrow().reason());
  }

  @Test
  void aFailureDuringTheCancellationIsSignedBySystem() {
    Change<ProcessRun> engine = cancelling().reconcile(FAILED,
        bySystem("evt-fail"));

    assertEquals(List.of(new RunClosed(occurrence("system", "evt-fail"), "c-1",
        "b-1", "failed", Optional.empty(), Optional.of("Atividade quebrou"))),
        engine.facts());
  }

  @Test
  void aClosedRunDoesNotCloseAgain() {
    assertTrue(closed().reconcile(FAILED, bySystem("e")).isEmpty());
  }

  @Test
  void aRejectedDecisionKeepsTheRunAndRecordsTheReason() {
    ProcessRun run = paused();

    Change<ProcessRun> rejected = run.rejectDecision(
        new TaskId("r-1.token-1"),
        new DecisionVerdict.Rejected(
            DecisionVerdict.Rejected.Reason.RUN_PAUSED),
        bySystem("evt-decided"));

    assertEquals(run, rejected.state());
    assertEquals(List.of(new RunFact.DecisionRejected(
        occurrence("system", "evt-decided"), "r-1.token-1", "run_paused",
        Optional.empty())), rejected.facts());
  }

  @Test
  void aDecisionThatDoesNotFitTheStepKeepsTheMessageOfTheInterpreter() {
    ProcessRun run = paused();

    Change<ProcessRun> rejected = run.rejectDecision(
        new TaskId("r-1.token-1"),
        new DecisionVerdict.Rejected(
            DecisionVerdict.Rejected.Reason.INVALID_DECISION,
            Optional.of("Preencha o campo Valor.")),
        bySystem("evt-decided"));

    assertEquals(List.of(new RunFact.DecisionRejected(
        occurrence("system", "evt-decided"), "r-1.token-1",
        "invalid_decision", Optional.of("Preencha o campo Valor."))),
        rejected.facts());
  }

  @Test
  void theEndWhileAPauseIsPendingDropsTheRequest() {
    Outcome done = new Outcome(Outcome.Kind.COMPLETED, "Comprado");
    Closed completed = new Closed(Closing.Cause.COMPLETED, Optional.of(done),
        Optional.empty());

    Change<ProcessRun> engine = pausePending().reconcile(completed,
        bySystem("evt-end"));

    assertEquals(Optional.empty(), engine.state().pending());
    assertEquals(List.of(new RunClosed(occurrence("system", "evt-end"), "c-1",
        "b-1", "completed", Optional.of(done), Optional.empty())),
        engine.facts());
  }
}
