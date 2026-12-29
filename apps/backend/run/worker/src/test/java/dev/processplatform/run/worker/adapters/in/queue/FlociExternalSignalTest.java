package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.run.worker.FlociRuns.WAIT;
import static dev.processplatform.run.worker.FlociRuns.externalSignal;
import static dev.processplatform.run.worker.FlociRuns.waitFor;
import static dev.processplatform.run.worker.FlociRuns.workspace;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.application.service.DeliverSignal;
import dev.processplatform.run.core.application.service.InterventionRequest;
import dev.processplatform.run.core.application.service.RequestCancellation;
import dev.processplatform.run.core.application.service.RunTarget;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.WorkspaceGrants;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.worker.FlociProfile;
import dev.processplatform.run.worker.FlociRuns;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

/**
 * Prova contra o Floci e o Temporal local: o sinal de fora entra pela rota
 * da run-inbox, chega à ativação que espera o evento no workflow de verdade,
 * e as repetições e as recusas não entregam nada nem vão à DLQ.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociExternalSignalTest {

  private static final String PAID = "pagamento-confirmado";
  private static final String SENDER = "conta-7731";
  private static final String KEY = "prove-int:" + SENDER;
  private static final WorkspaceId OTHER = new WorkspaceId("w-outro");
  private static final Grants MANAGER = workspace -> Uni.createFrom()
      .item(new WorkspaceGrants(workspace, new PersonId(FlociRuns.PERSON),
          Set.of(RunPermission.MANAGE)));

  @Inject
  StartRequestedRoute start;

  @Inject
  ExternalSignalRequestedRoute external;

  @Inject
  InboxRoutes routes;

  @Inject
  DeliverSignal deliverSignal;

  @Inject
  Runs runs;

  private void deliver(String type, RunId run) {
    routes.find(type).orElseThrow()
        .deliver(FlociRuns.command(type, run.value()))
        .await().atMost(WAIT);
  }

  private ProcessRun waitingRun(String startMessageRunId, InboxMessage start) {
    this.start.deliver(start).await().atMost(WAIT);
    return waitFor(runs, new RunId(startMessageRunId),
        found -> !found.activations().isEmpty());
  }

  private void sendExternal(String workspace, String run, String eventName) {
    external.deliver(externalSignal(workspace, run, SENDER, eventName))
        .await().atMost(WAIT);
  }

  private static boolean hasStep(ProcessRun run, String step) {
    return run.activations().stream().map(Activation::step)
        .anyMatch(step::equals);
  }

  private static long countStep(ProcessRun run, String step) {
    return run.activations().stream().map(Activation::step)
        .filter(step::equals).count();
  }

  @Test
  void deliversTheSignalToTheWaitingActivationOnce() {
    String run = UUID.randomUUID().toString();
    ProcessRun waiting = waitingRun(run, FlociRuns.signalStart(run));
    assertTrue(hasStep(waiting, "payment"), waiting::toString);

    sendExternal(workspace().value(), run, PAID);
    ProcessRun advanced = waitFor(runs, new RunId(run),
        found -> hasStep(found, "after"));

    assertTrue(!hasStep(advanced, "payment"), advanced::toString);
    assertEquals(1, countStep(advanced, "after"));
  }

  @Test
  void repeatingTheSameKeyDoesNotDeliverTwice() {
    String run = UUID.randomUUID().toString();
    ProcessRun waiting = waitingRun(run, FlociRuns.signalStart(run));
    Activation payment = waiting.activations().get(0);
    sendExternal(workspace().value(), run, PAID);
    waitFor(runs, new RunId(run), found -> hasStep(found, "after"));

    SignalVerdict repeated = deliverSignal.execute(new DeliverSignal.Command(
        workspace(), new RunId(run),
        new Signal(new IdempotencyKey(KEY), payment.id(), PAID),
        new CommandContext(Actor.system(),
            new IdempotencyKey("repeat-" + UUID.randomUUID()), "prove-hash",
            "prove-repeat")))
        .await().atMost(WAIT);

    ProcessRun after = runs.find(workspace(), new RunId(run)).await()
        .atMost(WAIT);
    assertEquals(new SignalVerdict.Accepted(), repeated);
    assertEquals(1, countStep(after, "after"));
  }

  @Test
  void answersARepeatedMessageWithTheSameKeyWithoutEffectOrDlq() {
    String run = UUID.randomUUID().toString();
    waitingRun(run, FlociRuns.signalStart(run));
    sendExternal(workspace().value(), run, PAID);
    waitFor(runs, new RunId(run), found -> hasStep(found, "after"));

    sendExternal(workspace().value(), run, PAID);

    ProcessRun after = runs.find(workspace(), new RunId(run)).await()
        .atMost(WAIT);
    assertEquals(1, countStep(after, "after"));
  }

  @Test
  void refusesAnotherWorkspaceWithoutEffect() {
    String run = UUID.randomUUID().toString();
    ProcessRun waiting = waitingRun(run, FlociRuns.signalStart(run));

    external.deliver(externalSignal(OTHER.value(), run, SENDER, PAID))
        .await().atMost(WAIT);

    ProcessRun unchanged = runs.find(workspace(), new RunId(run)).await()
        .atMost(WAIT);
    assertEquals(waiting.activations(), unchanged.activations());
  }

  @Test
  void refusesARunThatDoesNotExistWithoutDlq() {
    String handled = external.deliver(externalSignal(workspace().value(),
        UUID.randomUUID().toString(), SENDER, PAID)).await().atMost(WAIT);

    assertEquals(InboxRoute.OWN_LINE, handled);
  }

  @Test
  void refusesTheSignalWhenNoActivationWaitsForTheEvent() {
    String run = UUID.randomUUID().toString();
    ProcessRun waiting = waitingRun(run, FlociRuns.signalStart(run));

    sendExternal(workspace().value(), run, "outro-evento");

    ProcessRun unchanged = runs.find(workspace(), new RunId(run)).await()
        .atMost(WAIT);
    assertEquals(waiting.activations(), unchanged.activations());
  }

  @Test
  void refusesTheSignalWhenMoreThanOneActivationWaitsForTheEvent() {
    String run = UUID.randomUUID().toString();
    ProcessRun pair = waitingRun(run, FlociRuns.pairStart(run));
    assertEquals(2, pair.activations().size(), pair::toString);

    sendExternal(workspace().value(), run, PAID);

    ProcessRun unchanged = runs.find(workspace(), new RunId(run)).await()
        .atMost(WAIT);
    assertEquals(2, unchanged.activations().size());
    assertTrue(!hasStep(unchanged, "join"), unchanged::toString);
  }

  @Test
  void refusesTheSignalOfAClosedRunWithoutEffect() {
    String run = UUID.randomUUID().toString();
    waitingRun(run, FlociRuns.signalStart(run));
    new RequestCancellation(MANAGER, runs, Clock.systemUTC()).execute(
        new InterventionRequest(new RunTarget(workspace(), new RunId(run)),
            Optional.of("Prova do sinal"), new CommandRequest(
                new IdempotencyKey("prove-" + UUID.randomUUID()),
                "prove-hash", "prove-" + run)))
        .await().atMost(WAIT);
    deliver("run.cancel-requested.v1", new RunId(run));
    waitFor(runs, new RunId(run), ProcessRun::isClosed);

    sendExternal(workspace().value(), run, PAID);

    ProcessRun closed = runs.find(workspace(), new RunId(run)).await()
        .atMost(WAIT);
    assertEquals(Lifecycle.CLOSED, closed.lifecycle());
    assertTrue(!hasStep(closed, "after"), closed::toString);
  }
}
