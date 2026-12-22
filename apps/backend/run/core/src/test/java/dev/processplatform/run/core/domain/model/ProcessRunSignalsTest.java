package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.simpleForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.EngineState.Closed;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalWaitStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;
import dev.processplatform.run.core.domain.model.RunFact.StepDecided;

class ProcessRunSignalsTest {

  private static final String EVENT = "evt-step";
  private static final String PAID = "pagamento-confirmado";
  private static final Instant DUE = Instant.parse("2026-12-10T14:00:00Z");
  private static final SignalWaitStarted WAIT = new SignalWaitStarted(
      TOKEN_2, "n-wait", "Esperar pagamento", Optional.of(PAID),
      Optional.of(DUE));

  private static ProcessRun waiting() {
    return activeRun().project(WAIT, bySystem(EVENT)).state();
  }

  @Test
  void aWaitForAnEventWaitsForASignalWithoutATask() {
    Change<ProcessRun> started = activeRun().project(WAIT, bySystem(EVENT));

    assertEquals(List.of(new Activation(TOKEN_2, "n-wait",
        "Esperar pagamento", Activation.Waiting.SIGNAL, Optional.empty(),
        Optional.empty(), Optional.of(DUE), Optional.of(PAID),
        Optional.empty())), started.state().activations());
    assertEquals(List.of(new RunFact.SignalWaitStarted(
        occurrence("system", EVENT), "token-2", "n-wait", "Esperar pagamento",
        Optional.of(PAID), Optional.of(DUE))), started.facts());
    assertEquals("run.signal-wait-started.v1", started.facts().get(0).type());
  }

  @Test
  void waitingTheSameSignalAgainOrAfterTheEndChangesNothing() {
    ProcessRun closed = activeRun()
        .project(new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
            bySystem(EVENT))
        .state();

    assertTrue(waiting().project(WAIT, bySystem("evt-again")).isEmpty());
    assertTrue(closed.project(WAIT, bySystem("evt-late")).isEmpty());
  }

  @Test
  void theSignalIsRecordedForTheWaitAndGoesToTheWorker() {
    Change<ProcessRun> requested = waiting().requestSignal(TOKEN_2, PAID,
        byAna("k-signal"));

    assertEquals(Optional.of(NOW),
        requested.state().activation(TOKEN_2).orElseThrow()
            .signalReceivedAt());
    assertEquals(List.of(new RunFact.SignalRequested(
        occurrence("p-ana", "k-signal"), "token-2", PAID, "k-signal")),
        requested.facts());
    assertEquals("run.signal-requested.v1", requested.facts().get(0).type());
    assertEquals(new SignalReceipt(TOKEN_2, PAID, NOW),
        requested.state().signalReceipt(TOKEN_2, PAID));
  }

  @Test
  void theSignalKeepsTheOtherStepsInCourseAsTheyWere() {
    ProcessRun both = waiting()
        .project(new StepOpened(TOKEN_1, "n-task", "Conferir", simpleForm(),
            Optional.empty(), Optional.empty()), bySystem("evt-open"))
        .state();

    ProcessRun signalled = both.requestSignal(TOKEN_2, PAID,
        byAna("k-signal")).state();

    assertEquals(both.activations().get(1), signalled.activations().get(1));
    assertEquals(TOKEN_2, signalled.activations().get(0).id());
  }

  @Test
  void aPausedRunAcceptsTheSignal() {
    ProcessRun paused = waiting()
        .requestPause(Optional.empty(), byAna("k-pause")).state()
        .reconcile(new Paused(), bySystem("evt-paused")).state();

    assertEquals(1, paused.requestSignal(TOKEN_2, PAID, byAna("k-signal"))
        .facts().size());
  }

  @Test
  void aWaitWithoutAnEventAcceptsAnyEvent() {
    ProcessRun open = activeRun().project(new SignalWaitStarted(TOKEN_2,
        "n-wait", "Esperar", Optional.empty(), Optional.empty()),
        bySystem(EVENT)).state();

    assertEquals(1,
        open.requestSignal(TOKEN_2, "qualquer", byAna("k-1")).facts().size());
  }

  @Test
  void refusesTheSignalThatTheActivationDoesNotAwait() {
    ProcessRun withTask = waiting()
        .project(new StepOpened(TOKEN_1, "n-task", "Conferir", simpleForm(),
            Optional.empty(), Optional.empty()), bySystem("evt-open"))
        .state();

    assertRefused(RunError.Code.ACTIVATION_NOT_WAITING,
        () -> withTask.requestSignal(TOKEN_2, "outro", byAna("k-1")));
    assertRefused(RunError.Code.ACTIVATION_NOT_WAITING,
        () -> withTask.requestSignal(TOKEN_1, PAID, byAna("k-2")));
    assertRefused(RunError.Code.ACTIVATION_NOT_WAITING,
        () -> withTask.requestSignal(new ActivationId("token-9"), PAID,
            byAna("k-3")));
  }

  @Test
  void refusesTheSignalOfARunThatIsClosedOrBeingCancelled() {
    ProcessRun cancelling = waiting()
        .requestCancellation(Optional.empty(), byAna("k-cancel")).state();
    ProcessRun closed = waiting()
        .reconcile(new Closed(Closing.Cause.FAILED, Optional.empty(),
            Optional.empty()), bySystem("evt-fail"))
        .state();

    assertRefused(RunError.Code.RUN_CLOSED,
        () -> cancelling.requestSignal(TOKEN_2, PAID, byAna("k-1")));
    assertRefused(RunError.Code.RUN_CLOSED,
        () -> closed.requestSignal(TOKEN_2, PAID, byAna("k-2")));
  }

  @Test
  void refusesASignalWithoutAnEvent() {
    ProcessRun open = waiting();
    Authorship ana = byAna("k-1");

    assertThrows(IllegalArgumentException.class,
        () -> open.requestSignal(TOKEN_2, " ", ana));
  }

  @Test
  void theReceiptNeedsTheSignalRecordedForTheActivation() {
    ProcessRun open = waiting();

    assertThrows(IllegalStateException.class,
        () -> open.signalReceipt(TOKEN_2, PAID));
    assertThrows(IllegalStateException.class,
        () -> open.signalReceipt(TOKEN_1, PAID));
  }

  @Test
  void theDeliveredSignalEndsTheWaitAsTheDecisionOfItsActivation() {
    ProcessRun signalled = waiting()
        .requestSignal(TOKEN_2, PAID, byAna("k-signal")).state();

    Change<ProcessRun> delivered = signalled.project(new DecisionTaken(
        Optional.of(TOKEN_2), "n-wait", "Esperar pagamento",
        List.of("received")), bySystem("evt-signal"));

    assertTrue(delivered.state().activations().isEmpty());
    assertEquals(List.of(new StepDecided(occurrence("system", "evt-signal"),
        Optional.of("token-2"), "n-wait", "Esperar pagamento",
        List.of("received"))), delivered.facts());
  }

  @Test
  void aWaitThatLeavesWithoutTheSignalIsWithdrawnWithoutTellingTheTask() {
    Change<ProcessRun> withdrawn = waiting().project(
        new StepWithdrawn(TOKEN_2, "n-wait", "Esperar pagamento",
            StepWithdrawn.Reason.PATH_ENDED),
        bySystem("evt-ended"));

    assertTrue(withdrawn.state().activations().isEmpty());
    assertEquals(List.of(new RunFact.SignalWaitWithdrawn(
        occurrence("system", "evt-ended"), "token-2", "path_ended")),
        withdrawn.facts());
    assertEquals("run.signal-wait-withdrawn.v1",
        withdrawn.facts().get(0).type());
  }

  @Test
  void theRejectionOfTheEngineIsRecordedWithoutChangingTheRun() {
    ProcessRun open = waiting();
    Signal signal = new Signal(new IdempotencyKey("k-signal"), TOKEN_2, PAID);

    Change<ProcessRun> rejected = open.rejectSignal(signal,
        new SignalVerdict.Rejected(
            SignalVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING),
        bySystem("evt-signal"));

    assertEquals(open, rejected.state());
    assertEquals(List.of(new RunFact.SignalRejected(
        occurrence("system", "evt-signal"), "token-2", PAID, "k-signal",
        "activation_not_waiting")), rejected.facts());
    assertEquals("run.signal-rejected.v1", rejected.facts().get(0).type());
  }

  @Test
  void theSignalNeedsAnEvent() {
    IdempotencyKey key = new IdempotencyKey("k-1");

    assertThrows(IllegalArgumentException.class,
        () -> new Signal(key, TOKEN_2, " "));
    assertThrows(IllegalArgumentException.class,
        () -> new SignalReceipt(TOKEN_2, "", NOW));
  }
}
