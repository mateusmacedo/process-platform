package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.adHocForm;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.AdHocVerdict.Rejected;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;

class ProcessRunAdHocTest {

  private static final ActivationId AD_HOC = new ActivationId("ad-hoc-1");
  private static final IdempotencyKey REQUEST = new IdempotencyKey("k-adhoc");
  private static final Instant DUE = NOW.plus(Duration.ofDays(1));
  private static final TaskCandidate BUYERS = new TaskCandidate(
      TaskCandidate.Kind.GROUP, "g-buyers");
  private static final AdHocCommand.Open OPEN = open("Ligar para o fornecedor",
      Optional.of("Confirmar o prazo."), Optional.of(DUE), List.of(BUYERS));
  private static final AdHocCommand.Cancel CANCEL = new AdHocCommand.Cancel(
      REQUEST, AD_HOC);

  private static AdHocCommand.Open open(String name,
      Optional<String> instructions, Optional<Instant> dueAt,
      List<TaskCandidate> candidates) {
    return new AdHocCommand.Open(REQUEST, name, instructions, dueAt,
        new TaskCandidates(candidates));
  }

  private static ProcessRun withAdHoc() {
    return activeRun()
        .project(new StepOpened(AD_HOC, AD_HOC.value(), OPEN.name(),
            adHocForm(), Optional.empty(), OPEN.dueAt()),
            bySystem("evt-open"))
        .state();
  }

  @Test
  void theRequestKeepsTheRunAsItIsAndGoesToTheWorker() {
    ProcessRun run = activeRun();

    Change<ProcessRun> requested = run.requestAdHoc(OPEN, byAna("k-adhoc"));

    assertEquals(run, requested.state());
    assertEquals(List.of(new RunFact.AdHocActivityRequested(
        occurrence("p-ana", "k-adhoc"), "k-adhoc", "Ligar para o fornecedor",
        Optional.of("Confirmar o prazo."), Optional.of(DUE),
        new TaskCandidates(List.of(BUYERS)))), requested.facts());
    assertEquals("run.ad-hoc-activity-requested.v1",
        requested.facts().get(0).type());
  }

  @Test
  void theOpenTaskIsAdHocBecauseItsAddressIsItsActivation() {
    Activation opened = withAdHoc().activation(AD_HOC).orElseThrow();
    Activation ofTheFlow = activeRun()
        .project(new StepOpened(TOKEN_1, "n-task", "Conferir", simpleForm(),
            Optional.empty(), Optional.empty()), bySystem("evt-step"))
        .state().activation(TOKEN_1).orElseThrow();

    assertTrue(opened.isAdHoc());
    assertFalse(opened.isCompensation());
    assertFalse(ofTheFlow.isAdHoc());
  }

  @Test
  void onlyTheOpenAdHocTaskIsCancelled() {
    ProcessRun run = withAdHoc()
        .project(new StepOpened(TOKEN_1, "n-task", "Conferir", simpleForm(),
            Optional.empty(), Optional.empty()), bySystem("evt-step"))
        .state();

    Change<ProcessRun> requested = run.requestAdHoc(CANCEL, byAna("k-adhoc"));

    assertEquals(run, requested.state());
    assertEquals(List.of(new RunFact.AdHocActivityCancelRequested(
        occurrence("p-ana", "k-adhoc"), "ad-hoc-1", "k-adhoc")),
        requested.facts());
    assertEquals("run.ad-hoc-activity-cancel-requested.v1",
        requested.facts().get(0).type());
    assertRefused(RunError.Code.ACTIVATION_NOT_WAITING,
        () -> run.requestAdHoc(new AdHocCommand.Cancel(REQUEST, TOKEN_1),
            byAna("k-1")));
    assertRefused(RunError.Code.ACTIVATION_NOT_WAITING,
        () -> activeRun().requestAdHoc(CANCEL, byAna("k-2")));
  }

  @Test
  void theCancelledTaskLeavesWithItsReasonAndTheTaskIsWithdrawn() {
    Change<ProcessRun> withdrawn = withAdHoc().project(new StepWithdrawn(
        AD_HOC, AD_HOC.value(), OPEN.name(),
        StepWithdrawn.Reason.CANCELLED), bySystem("evt-cancel"));

    assertTrue(withdrawn.state().activations().isEmpty());
    assertEquals(List.of(new RunFact.TaskWithdrawn(
        occurrence("system", "evt-cancel"), "r-1.ad-hoc-1", "ad-hoc-1",
        "cancelled")), withdrawn.facts());
  }

  @Test
  void theDecisionOfTheTaskTakesItOutOfTheRun() {
    ProcessRun decided = withAdHoc().project(new DecisionTaken(
        Optional.of(AD_HOC), AD_HOC.value(), OPEN.name(),
        List.of("completed")), bySystem("evt-done")).state();

    assertTrue(decided.activations().isEmpty());
  }

  @Test
  void onlyAnActiveRunAcceptsTheRequest() {
    ProcessRun pausing = withAdHoc().requestPause(Optional.empty(),
        byAna("k-pause")).state();
    ProcessRun paused = pausing.reconcile(new Paused(), bySystem("evt-paused"))
        .state();
    ProcessRun cancelling = withAdHoc()
        .requestCancellation(Optional.empty(), byAna("k-cancel")).state();
    ProcessRun closed = activeRun()
        .project(new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
            bySystem("evt-end"))
        .state();

    for (AdHocCommand command : List.of(OPEN, CANCEL)) {
      assertRefused(RunError.Code.RUN_PAUSED,
          () -> pausing.requestAdHoc(command, byAna("k-1")));
      assertRefused(RunError.Code.RUN_PAUSED,
          () -> paused.requestAdHoc(command, byAna("k-2")));
      assertRefused(RunError.Code.RUN_CLOSED,
          () -> cancelling.requestAdHoc(command, byAna("k-3")));
      assertRefused(RunError.Code.RUN_CLOSED,
          () -> closed.requestAdHoc(command, byAna("k-4")));
    }
  }

  @Test
  void theDueDateHasToBeAhead() {
    assertRefused(RunError.Code.INVALID_INPUT,
        () -> activeRun().requestAdHoc(open("Ligar", Optional.empty(),
            Optional.of(NOW), List.of()), byAna("k-1")));
  }

  @Test
  void theRequestIsTrimmedAndBlankInstructionsAreNone() {
    AdHocCommand.Open trimmed = open("  Ligar  ", Optional.of("  "),
        Optional.empty(), List.of());

    assertEquals("Ligar", trimmed.name());
    assertEquals(Optional.empty(), trimmed.instructions());
  }

  @Test
  void refusesARequestOutOfTheLimits() {
    List<TaskCandidate> tooMany = Collections.nCopies(
        AdHocCommand.MAX_CANDIDATES + 1, BUYERS);

    assertInvalid(() -> open(" ", Optional.empty(), Optional.empty(),
        List.of()));
    assertInvalid(() -> open("x".repeat(AdHocCommand.MAX_NAME + 1),
        Optional.empty(), Optional.empty(), List.of()));
    assertInvalid(() -> open("Ligar",
        Optional.of("x".repeat(AdHocCommand.MAX_INSTRUCTIONS + 1)),
        Optional.empty(), List.of()));
    assertInvalid(() -> open("Ligar", Optional.empty(), Optional.empty(),
        tooMany));
    assertInvalid(() -> open("Ligar", Optional.empty(), Optional.empty(),
        List.of(BUYERS, BUYERS)));
  }

  private static void assertInvalid(Runnable asked) {
    assertRefused(RunError.Code.INVALID_INPUT, asked);
  }

  @Test
  void theRejectionTellsWhichRequestTheEngineRefused() {
    ProcessRun run = activeRun();

    Change<ProcessRun> opening = run.rejectAdHoc(OPEN,
        new Rejected(Rejected.Reason.RUN_PAUSED), bySystem("evt-adhoc"));
    Change<ProcessRun> cancelling = run.rejectAdHoc(CANCEL,
        new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING),
        bySystem("evt-adhoc"));

    assertEquals(run, opening.state());
    assertEquals(List.of(new RunFact.AdHocActivityRejected(
        occurrence("system", "evt-adhoc"), "k-adhoc",
        Optional.of("Ligar para o fornecedor"), Optional.empty(),
        "run_paused")), opening.facts());
    assertEquals(List.of(new RunFact.AdHocActivityRejected(
        occurrence("system", "evt-adhoc"), "k-adhoc", Optional.empty(),
        Optional.of("ad-hoc-1"), "activation_not_waiting")),
        cancelling.facts());
    assertEquals("run.ad-hoc-activity-rejected.v1",
        opening.facts().get(0).type());
  }
}
