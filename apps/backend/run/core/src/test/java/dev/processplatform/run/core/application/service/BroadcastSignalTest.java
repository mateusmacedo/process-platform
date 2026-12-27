package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.SignalDelivery;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;

class BroadcastSignalTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final String SIGNAL = "parada";

  private final StartRig rig = new StartRig(new ScriptedExpressions());
  private final List<RunId> delivered = new ArrayList<>();
  private final List<SignalBroadcast> broadcasts = new ArrayList<>();

  private BroadcastSignal broadcastTo(List<RunId> hearing,
      SignalDelivery delivery) {
    return new BroadcastSignal(
        (workspace, signal) -> Uni.createFrom().item(hearing), delivery,
        rig.events());
  }

  /** Dois processos, cada um com um Início inscrito no sinal. */
  private void subscribeTwoStarts() {
    rig.processes().publish(StartSamples.PROCESS, StartSamples.PROCESS_NAME,
        StartGraphs.alternatives(StartGraphs.bySignal("s-1", SIGNAL)));
    rig.subscriptions()
        .put(StartSamples.binding(StartSamples.bySignal("s-1", SIGNAL)));
    rig.subscriptions().put(StartSamples.bindingOf(new BindingRef("k-sell", 1),
        StartSamples.bySignal("s-1", SIGNAL)));
  }

  private static BroadcastSignal.Command thrownAt(int depth) {
    return new BroadcastSignal.Command(WORKSPACE,
        Optional.of(new RunId("r-1")), SIGNAL, Map.of("motivo", "chuva"),
        "evt-1", CausalChain.of(depth, null), "corr-1");
  }

  private SignalDelivery recording() {
    return (run, broadcast) -> Uni.createFrom().item(() -> {
      delivered.add(run);
      broadcasts.add(broadcast);
      return true;
    });
  }

  private static BroadcastSignal.Command command(Optional<RunId> source) {
    return new BroadcastSignal.Command(WORKSPACE, source, SIGNAL,
        Map.of("motivo", "chuva"), "evt-1", CausalChain.person(), "corr-1");
  }

  @Test
  void deliversToEveryListenerButTheOneThatThrew() {
    BroadcastSignal useCase = broadcastTo(
        List.of(new RunId("r-1"), new RunId("r-2"), new RunId("r-3")),
        recording());

    BroadcastSignal.Reach reach = useCase
        .execute(command(Optional.of(new RunId("r-2")))).await()
        .indefinitely();

    assertEquals(new BroadcastSignal.Reach(
        List.of(new RunId("r-1"), new RunId("r-3")), List.of(), List.of()),
        reach);
    assertEquals(2, reach.subscribed());
    assertEquals(List.of(new RunId("r-1"), new RunId("r-3")), delivered);
    assertEquals(new SignalBroadcast("evt-1", SIGNAL,
        Map.of("motivo", "chuva")), broadcasts.get(0));
  }

  @Test
  void deliversAnOutsideSignalToAllListeners() {
    BroadcastSignal useCase = broadcastTo(List.of(new RunId("r-1")),
        recording());

    BroadcastSignal.Reach reach = useCase.execute(command(Optional.empty()))
        .await().indefinitely();

    assertEquals(List.of(new RunId("r-1")), reach.received());
  }

  @Test
  void tellsTheRunsThatHadAlreadyClosedFromTheOnesThatReceived() {
    BroadcastSignal useCase = broadcastTo(
        List.of(new RunId("r-1"), new RunId("r-2"), new RunId("r-3")),
        (run, broadcast) -> Uni.createFrom()
            .item(!run.equals(new RunId("r-2"))));

    BroadcastSignal.Reach reach = useCase.execute(command(Optional.empty()))
        .await().indefinitely();

    assertEquals(List.of(new RunId("r-1"), new RunId("r-3")),
        reach.received());
    assertEquals(List.of(new RunId("r-2")), reach.closed());
    assertEquals(3, reach.subscribed());
  }

  @Test
  void theSignalWithoutListenersIsLost() {
    BroadcastSignal useCase = broadcastTo(List.of(), recording());

    BroadcastSignal.Reach reach = useCase.execute(command(Optional.empty()))
        .await().indefinitely();

    assertEquals(new BroadcastSignal.Reach(List.of(), List.of(), List.of()),
        reach);
    assertEquals(0, reach.started());
    assertEquals(0, reach.subscribed());
    assertEquals(List.of(), delivered);
  }

  @Test
  void aFailedDeliveryFailsTheCommandForRedelivery() {
    BroadcastSignal useCase = broadcastTo(List.of(new RunId("r-1")),
        (run, broadcast) -> Uni.createFrom()
            .failure(new IllegalStateException("motor fora")));

    UniAwait<BroadcastSignal.Reach> broadcast = useCase
        .execute(command(Optional.empty())).await();

    assertThrows(IllegalStateException.class, broadcast::indefinitely);
  }

  @Test
  void reachesTheListenersAndEachStartOfTheSignal() {
    subscribeTwoStarts();
    BroadcastSignal useCase = broadcastTo(List.of(new RunId("r-2")),
        recording());

    BroadcastSignal.Reach reach = useCase.execute(thrownAt(0)).await()
        .indefinitely();

    assertEquals(1, reach.subscribed());
    assertEquals(2, reach.started());
    assertEquals(List.of("b-1/k-buy/s-1/evt-1", "b-1/k-sell/s-1/evt-1"),
        rig.requested());
    assertEquals(CausalChain.of(1, null),
        reach.starts().getFirst().occurrence().chain());
  }

  @Test
  void theSignalDeliveredAgainDoesNotReachTheRunsItStarted() {
    subscribeTwoStarts();
    BroadcastSignal.Reach first = broadcastTo(List.of(), recording())
        .execute(command(Optional.empty())).await().indefinitely();
    RunId started = first.starts().getFirst().run().orElseThrow();

    BroadcastSignal.Reach again = broadcastTo(
        List.of(started, new RunId("r-2")), recording())
        .execute(command(Optional.empty())).await().indefinitely();

    assertEquals(List.of(new RunId("r-2")), again.received());
    assertEquals(2, again.started());
    assertEquals(2, rig.requested().size());
  }

  @Test
  void theChainPastTheMaximumStartsNothingAndStillReachesTheListeners() {
    subscribeTwoStarts();
    BroadcastSignal useCase = broadcastTo(List.of(new RunId("r-2")),
        recording());

    BroadcastSignal.Reach reach = useCase
        .execute(thrownAt(CausalChain.MAX_DEPTH)).await().indefinitely();

    assertEquals(List.of(new RunId("r-2")), reach.received());
    assertEquals(0, reach.started());
    assertEquals(
        List.of(Optional.of(StartRefusal.CHAIN_TOO_DEEP),
            Optional.of(StartRefusal.CHAIN_TOO_DEEP)),
        reach.starts().stream().map(StartFiring::refusal).toList());
    assertEquals(List.of(), rig.requested());
  }
}
