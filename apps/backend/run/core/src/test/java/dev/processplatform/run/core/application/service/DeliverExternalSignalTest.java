package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.context;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.ExternalSignalVerdict;
import dev.processplatform.run.core.domain.model.ExternalSignalVerdict.Delivered;
import dev.processplatform.run.core.domain.model.ExternalSignalVerdict.Refused;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalWaitStarted;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.WorkspaceId;

class DeliverExternalSignalTest {

  private static final String PAID = "pagamento-confirmado";
  private static final WorkspaceId OTHER = new WorkspaceId("w-outro");
  private static final CommandContext DELIVERY = context(
      Actor.of(FakeGrants.ANA), "evt-external");

  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryRunTimeline timeline = new InMemoryRunTimeline();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final DeliverExternalSignal deliverExternalSignal = new DeliverExternalSignal(
      runs, new DeliverSignal(runs, timeline, engine,
          CLOCK));

  @BeforeEach
  void storeTheRunWaitingForOneActivation() {
    runs.put(WORKSPACE, waitingOn(TOKEN_2, PAID));
  }

  private static ProcessRun waitingOn(
      dev.processplatform.run.core.domain.model.ActivationId activation,
      String eventName) {
    return activeRun()
        .project(new SignalWaitStarted(activation, "n-" + activation.value(),
            "Esperar", Optional.of(eventName), Optional.empty()),
            bySystem("evt-" + activation.value()))
        .state();
  }

  private static DeliverExternalSignal.Command command(RunId run,
      WorkspaceId workspace, String eventName) {
    return new DeliverExternalSignal.Command(workspace, run, "int-01",
        "conta-7731", eventName, DELIVERY);
  }

  private ExternalSignalVerdict deliver(String eventName) {
    return await(deliverExternalSignal.execute(
        command(RUN, WORKSPACE, eventName)));
  }

  private void closeTheRun() {
    runs.put(WORKSPACE, runs.get(WORKSPACE, RUN).reconcile(
        new EngineState.Closed(Closing.Cause.FAILED, Optional.empty(),
            Optional.empty()),
        bySystem("e")).state());
  }

  @Test
  void deliversTheSignalToTheOnlyActivationWaitingForTheEvent() {
    engine.answerSignals(new SignalVerdict.Accepted());

    assertEquals(new Delivered(new SignalVerdict.Accepted()), deliver(PAID));
    assertEquals(List.of("signal r-1 token-2 " + PAID
        + " int-01:conta-7731 evt-external"), engine.calls());
  }

  @Test
  void passesTheEngineRefusalThroughAsDelivered() {
    engine.answerSignals(new SignalVerdict.Rejected(
        SignalVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING));

    assertEquals(new Delivered(new SignalVerdict.Rejected(
        SignalVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING)), deliver(PAID));
  }

  @Test
  void refusesWhenNoActivationWaitsForTheEvent() {
    assertEquals(new Refused(Refused.Reason.ACTIVATION_NOT_WAITING),
        deliver("outro-evento"));
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void refusesWhenMoreThanOneActivationWaitsForTheEvent() {
    runs.put(WORKSPACE, activeRun()
        .project(new SignalWaitStarted(TOKEN_1, "n-1", "Esperar",
            Optional.of(PAID), Optional.empty()), bySystem("evt-1"))
        .state()
        .project(new SignalWaitStarted(TOKEN_2, "n-2", "Esperar",
            Optional.of(PAID), Optional.empty()), bySystem("evt-2"))
        .state());

    assertEquals(new Refused(Refused.Reason.ACTIVATION_AMBIGUOUS),
        deliver(PAID));
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void refusesARunThatDoesNotExist() {
    assertEquals(new Refused(Refused.Reason.RUN_NOT_FOUND),
        await(deliverExternalSignal.execute(
            command(new RunId("r-ausente"), WORKSPACE, PAID))));
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void answersAsNotFoundARunOfAnotherWorkspace() {
    assertEquals(new Refused(Refused.Reason.RUN_NOT_FOUND),
        await(deliverExternalSignal.execute(command(RUN, OTHER, PAID))));
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void refusesTheSignalOfAClosedRunWithoutReachingTheEngine() {
    closeTheRun();

    assertEquals(new Refused(Refused.Reason.RUN_CLOSED), deliver(PAID));
    assertTrue(engine.calls().isEmpty());
    assertTrue(runs.facts().isEmpty());
  }
}
