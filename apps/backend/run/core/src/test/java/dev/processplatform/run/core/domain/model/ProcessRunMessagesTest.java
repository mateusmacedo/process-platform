package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertRefused;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.EngineState.Closed;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityCancelled;
import dev.processplatform.run.core.domain.model.InterpreterEffect.CorrelationKeys;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageListeners;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageSent;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageWaitStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;

/** As mensagens do processo no agregado e na linha do tempo da execução. */
class ProcessRunMessagesTest {

  private static final String EVENT = "evt-step";
  private static final String PAID = "pagamento";
  private static final Instant DUE = Instant.parse("2026-12-10T14:00:00Z");
  private static final Map<String, Object> VALUES = Map.of("valor", 10);
  private static final MessageWaitStarted WAIT = new MessageWaitStarted(
      TOKEN_2, "n-wait", "Esperar pagamento", List.of(PAID),
      Optional.of(DUE));
  private static final MessageListener LISTENER = new MessageListener(
      new MessageSubscription("n-wait", "token-2", PAID),
      "Esperar pagamento", Optional.empty());

  private static ProcessRun waiting() {
    return activeRun().project(WAIT, bySystem(EVENT)).state()
        .project(new MessageListeners(List.of(LISTENER)), bySystem(EVENT))
        .state();
  }

  private static ProcessRun finished(ProcessRun run) {
    return run.project(
        new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
        bySystem("evt-end")).state();
  }

  @Test
  void aWaitForAMessageHoldsTheStepWithoutATask() {
    Change<ProcessRun> started = activeRun().project(WAIT, bySystem(EVENT));

    assertEquals(List.of(new Activation(TOKEN_2, "n-wait",
        "Esperar pagamento", Activation.Waiting.MESSAGE, Optional.empty(),
        Optional.empty(), Optional.of(DUE))), started.state().activations());
    assertEquals(List.of(new RunFact.MessageWaitStarted(
        occurrence("system", EVENT), "token-2", "n-wait", "Esperar pagamento",
        List.of(PAID), Optional.of(DUE))), started.facts());
    assertEquals("run.message-wait-started.v1",
        started.facts().get(0).type());
  }

  @Test
  void waitingTheSameMessageAgainOrAfterTheEndChangesNothing() {
    ProcessRun closed = finished(activeRun());

    assertTrue(waiting().project(WAIT, bySystem("evt-again")).isEmpty());
    assertTrue(closed.project(WAIT, bySystem("evt-late")).isEmpty());
  }

  @Test
  void whoWaitsChangesWithoutAFactAndEndsWithTheRun() {
    Change<ProcessRun> change = activeRun().project(
        new MessageListeners(List.of(LISTENER)), bySystem(EVENT));

    assertEquals(List.of(), change.facts());
    assertEquals(List.of(LISTENER), change.state().messages().current());
    assertEquals(List.of(), finished(change.state()).messages().current());
  }

  @Test
  void theMessageIsRecordedForTheWaitAndGoesToTheWorkerWithItsValues() {
    Change<ProcessRun> requested = waiting().requestMessage(TOKEN_2, PAID,
        VALUES, byAna("k-message"));

    assertEquals(List.of(new RunFact.MessageRequested(
        occurrence("p-ana", "k-message"), "token-2", PAID, "k-message",
        VALUES)), requested.facts());
    assertEquals("run.message-requested.v1",
        requested.facts().get(0).type());
    assertEquals(new MessageReceipt(TOKEN_2, PAID, NOW),
        requested.state().messageReceipt(TOKEN_2, PAID));
  }

  @Test
  void theBoundaryOfAStepAlsoReceivesTheAddressedMessage() {
    MessageListener boundary = new MessageListener(
        new MessageSubscription("n-task", "token-1", "cancelamento"),
        "Separar", Optional.of(new TaskForm.ExceptionOption("e-cancel",
            "Cancelado", true)));
    ProcessRun run = activeRun().project(
        new MessageListeners(List.of(boundary)), bySystem(EVENT)).state();

    assertEquals(1, run.requestMessage(TOKEN_1, "cancelamento", Map.of(),
        byAna("k-1")).facts().size());
  }

  @Test
  void aPausedRunAcceptsTheMessage() {
    ProcessRun paused = waiting()
        .requestPause(Optional.empty(), byAna("k-pause")).state()
        .reconcile(new Paused(), bySystem("evt-paused")).state();

    assertEquals(1, paused.requestMessage(TOKEN_2, PAID, VALUES,
        byAna("k-message")).facts().size());
  }

  @Test
  void refusesTheMessageThatTheActivationDoesNotAwait() {
    ProcessRun run = waiting();
    Authorship ana = byAna("k-1");

    assertRefused(RunError.Code.ACTIVATION_NOT_WAITING,
        () -> run.requestMessage(TOKEN_2, "outra", VALUES, ana));
    assertRefused(RunError.Code.ACTIVATION_NOT_WAITING,
        () -> run.requestMessage(TOKEN_1, PAID, VALUES, ana));
  }

  @Test
  void refusesTheMessageOfARunThatIsClosedOrBeingCancelled() {
    ProcessRun cancelling = waiting()
        .requestCancellation(Optional.empty(), byAna("k-cancel")).state();
    ProcessRun closed = waiting()
        .reconcile(new Closed(Closing.Cause.FAILED, Optional.empty(),
            Optional.empty()), bySystem("evt-fail"))
        .state();
    Authorship ana = byAna("k-1");

    assertRefused(RunError.Code.RUN_CLOSED,
        () -> cancelling.requestMessage(TOKEN_2, PAID, VALUES, ana));
    assertRefused(RunError.Code.RUN_CLOSED,
        () -> closed.requestMessage(TOKEN_2, PAID, VALUES, ana));
  }

  @Test
  void refusesAMessageWithoutAName() {
    ProcessRun run = waiting();
    Authorship ana = byAna("k-1");

    assertThrows(IllegalArgumentException.class,
        () -> run.requestMessage(TOKEN_2, " ", VALUES, ana));
  }

  @Test
  void theReceiptNeedsTheMessageRecordedForTheActivation() {
    ProcessRun run = waiting();

    assertThrows(IllegalStateException.class,
        () -> run.messageReceipt(TOKEN_2, PAID));
    assertThrows(IllegalStateException.class,
        () -> run.messageReceipt(TOKEN_1, PAID));
  }

  @Test
  void aWaitThatLeavesWithoutTheMessageIsWithdrawn() {
    Change<ProcessRun> withdrawn = waiting().project(
        new StepWithdrawn(TOKEN_2, "n-wait", "Esperar pagamento",
            StepWithdrawn.Reason.PATH_ENDED),
        bySystem("evt-ended"));

    assertTrue(withdrawn.state().activations().isEmpty());
    assertEquals(List.of(new RunFact.MessageWaitWithdrawn(
        occurrence("system", "evt-ended"), "token-2", "path_ended")),
        withdrawn.facts());
    assertEquals("run.message-wait-withdrawn.v1",
        withdrawn.facts().get(0).type());
  }

  @Test
  void theRejectionOfTheEngineIsRecordedWithoutTheValues() {
    ProcessRun run = waiting();
    AddressedMessage message = new AddressedMessage("m-1", "evt-m", "token-2",
        PAID, VALUES);

    Change<ProcessRun> rejected = run.rejectMessage(message,
        new MessageVerdict.Rejected(
            MessageVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING),
        bySystem("evt-m"));

    assertEquals(run, rejected.state());
    assertEquals(List.of(new RunFact.MessageRejected(
        occurrence("system", "evt-m"), "token-2", PAID, "m-1",
        "activation_not_waiting")), rejected.facts());
    assertEquals("run.message-rejected.v1", rejected.facts().get(0).type());
  }

  @Test
  void theSentAndCaughtMessagesBecomeFacts() {
    ProcessRun run = activeRun();

    Change<ProcessRun> sent = run.project(
        new MessageSent("n-send", "Avisar", PAID, VALUES),
        bySystem("evt-1"));
    Change<ProcessRun> caught = run.project(new MessageCaught("n-task",
        "Separar", "e-cancel", "Cancelado", "cancelamento", true),
        bySystem("evt-2"));

    assertEquals(List.of(new RunFact.MessageSent(
        occurrence("system", "evt-1"), "n-send", "Avisar", PAID, VALUES)),
        sent.facts());
    assertEquals(List.of(new RunFact.MessageCaught(
        occurrence("system", "evt-2"), "n-task", "Separar", "e-cancel",
        "Cancelado", "cancelamento", true)), caught.facts());
    assertEquals("run.message-sent.v1", sent.facts().get(0).type());
    assertEquals("run.message-caught.v1", caught.facts().get(0).type());
  }

  @Test
  void theSentMessageCarriesTheDeclaredRetention() {
    Change<ProcessRun> sent = activeRun().project(new MessageSent("n-send",
        "Avisar", PAID, VALUES, Optional.of("PT24H")), bySystem("evt-1"));

    assertEquals(List.of(new RunFact.MessageSent(
        occurrence("system", "evt-1"), "n-send", "Avisar", PAID, VALUES,
        Optional.of("PT24H"))), sent.facts());
  }

  @Test
  void theCorrelationKeysChangeWithoutAFactAndStayAfterTheEnd() {
    List<RunKeyValue> keys = List.of(CorrelationSamples
        .value(CorrelationSamples.ORDER, 7.0));

    Change<ProcessRun> change = waiting().project(new CorrelationKeys(keys),
        bySystem(EVENT));

    assertEquals(List.of(), change.facts());
    assertEquals(keys, change.state().correlationKeys());
    assertEquals(List.of(LISTENER), change.state().messages().current());
    assertEquals(keys, finished(change.state()).correlationKeys());
  }

  @Test
  void theKeysOfTheRunSurviveEveryOtherChange() {
    List<RunKeyValue> keys = List.of(CorrelationSamples
        .value(CorrelationSamples.ORDER, 7.0));
    ProcessRun run = activeRun()
        .project(new CorrelationKeys(keys), bySystem(EVENT)).state()
        .project(WAIT, bySystem(EVENT)).state()
        .project(new MessageListeners(List.of(LISTENER)), bySystem(EVENT))
        .state().requestPause(Optional.empty(), byAna("k-pause")).state();

    assertEquals(keys, run.correlationKeys());
  }

  @Test
  void theActivityThatTheMessageCancelledBecomesAFact() {
    Optional<BoundaryRef> boundary = Optional
        .of(new BoundaryRef("borda", "Cancelado", "message"));
    Change<ProcessRun> cancelled = activeRun().project(
        new ActivityCancelled(TOKEN_1, "n-call", "Cobrar", "Chamar API",
            Optional.of("cancelamento"), boundary),
        bySystem("evt-1"));

    assertEquals(List.of(new RunFact.ActivityCancelled(
        occurrence("system", "evt-1"), "token-1", "n-call", "Cobrar",
        "Chamar API", Optional.of("cancelamento"), boundary)),
        cancelled.facts());
    assertEquals("run.activity-cancelled.v1",
        cancelled.facts().get(0).type());
  }

  @Test
  void theClosedRunDoesNotRecordMessages() {
    Change<ProcessRun> late = finished(activeRun()).project(
        new MessageSent("n-send", "Avisar", PAID, VALUES),
        bySystem("evt-late"));

    assertTrue(late.isEmpty());
  }
}
