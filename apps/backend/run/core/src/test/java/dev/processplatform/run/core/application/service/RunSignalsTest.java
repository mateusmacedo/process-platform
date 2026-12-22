package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.context;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalWaitStarted;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact.SignalRejected;
import dev.processplatform.run.core.domain.model.RunFact.SignalRequested;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalReceipt;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.SignalVerdict.Rejected;
import dev.processplatform.run.core.domain.model.TimelineEntry;

class RunSignalsTest {

  private static final String PAID = "pagamento-confirmado";
  private static final Signal SIGNAL = new Signal(
      new IdempotencyKey("k-signal"), TOKEN_2, PAID);
  private static final CommandContext DELIVERY = context(
      Actor.of(FakeGrants.ANA), "evt-signal");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryRunTimeline timeline = new InMemoryRunTimeline();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final RequestSignal requestSignal = new RequestSignal(grants, runs,
      CLOCK);
  private final DeliverSignal deliverSignal = new DeliverSignal(runs,
      timeline, engine, CLOCK);

  @BeforeEach
  void storeTheWaitingRunAndAllowTheManager() {
    runs.put(WORKSPACE, waitingRun());
    grants.allow(WORKSPACE, RunPermission.MANAGE);
  }

  private static ProcessRun waitingRun() {
    return activeRun()
        .project(new SignalWaitStarted(TOKEN_2, "n-wait", "Esperar",
            Optional.of(PAID), Optional.empty()), bySystem("evt-wait"))
        .state();
  }

  private static RequestSignal.Command request(ActivationId activation,
      String eventName) {
    return new RequestSignal.Command(new RunTarget(WORKSPACE, RUN),
        activation, eventName, new CommandRequest(
            new IdempotencyKey("k-signal"), "hash-k-signal", "corr-1"));
  }

  private SignalVerdict deliver() {
    return await(deliverSignal.execute(
        new DeliverSignal.Command(WORKSPACE, RUN, SIGNAL, DELIVERY)));
  }

  private void closeTheRun() {
    runs.put(WORKSPACE, waitingRun().reconcile(new EngineState.Closed(
        Closing.Cause.FAILED, Optional.empty(), Optional.empty()),
        bySystem("e")).state());
  }

  private void recordFact(String eventId, String type, String cause) {
    timeline.append(WORKSPACE, RUN, new TimelineEntry(eventId, type,
        "system", CLOCK.instant(), "corr-1", cause, "{}"));
  }

  @Test
  void recordsTheSignalForTheWorkerAndAnswersWithTheReceipt() {
    SignalReceipt receipt = await(requestSignal.execute(request(TOKEN_2,
        PAID)));

    assertEquals(new SignalReceipt(TOKEN_2, PAID, NOW), receipt);
    assertEquals(List.of(new SignalRequested(occurrence("p-ana", "k-signal"),
        "token-2", PAID, "k-signal")), runs.facts());
    assertEquals(List.of(new CommandContext(Actor.of(FakeGrants.ANA),
        new IdempotencyKey("k-signal"), "hash-k-signal", "corr-1")),
        runs.contexts());
  }

  @Test
  void refusesTheSignalForAnActivationThatDoesNotAwaitIt() {
    assertFails(Code.ACTIVATION_NOT_WAITING,
        requestSignal.execute(request(TOKEN_2, "outro-evento")));
    assertFails(Code.ACTIVATION_NOT_WAITING, requestSignal
        .execute(request(new ActivationId("token-9"), PAID)));
    assertEquals(0, runs.writes());
  }

  @Test
  void withoutThePermissionTheSignalIsRefused() {
    grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN,
        requestSignal.execute(request(TOKEN_2, PAID)));
    assertEquals(0, runs.writes());
  }

  @Test
  void deliversTheSignalWithItsIdAndTheMessageAsTheCause() {
    SignalVerdict verdict = deliver();

    assertEquals(new SignalVerdict.Accepted(), verdict);
    assertEquals(List.of("signal r-1 token-2 " + PAID + " k-signal evt-signal"),
        engine.calls());
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void recordsTheRejectionOfTheEngineSignedByTheSystem() {
    engine.answerSignals(
        new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING));

    SignalVerdict verdict = deliver();

    assertEquals(new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING),
        verdict);
    assertEquals(List.of(new SignalRejected(
        occurrence("system", "evt-signal"), "token-2", PAID, "k-signal",
        "activation_not_waiting")), runs.facts());
    assertEquals(List.of(DELIVERY), runs.contexts());
  }

  @Test
  void aSignalForAClosedRunIsRejectedWithoutTheEngine() {
    closeTheRun();

    SignalVerdict verdict = deliver();

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), verdict);
    assertTrue(engine.calls().isEmpty());
    assertEquals(List.of(new SignalRejected(
        occurrence("system", "evt-signal"), "token-2", PAID, "k-signal",
        "run_closed")), runs.facts());
  }

  @Test
  void aSignalDeliveredAgainAfterTheRunClosedRecordsNothing() {
    closeTheRun();
    recordFact("f-decided", "run.step-decided.v1", "evt-signal");

    SignalVerdict verdict = deliver();

    assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED), verdict);
    assertTrue(engine.calls().isEmpty());
    assertTrue(runs.facts().isEmpty());
  }

  @Test
  void aSignalForARunThatDoesNotExistIsNotFound() {
    runs.clear();

    assertFails(Code.NOT_FOUND, deliverSignal.execute(
        new DeliverSignal.Command(WORKSPACE, RUN, SIGNAL, DELIVERY)));
  }
}
