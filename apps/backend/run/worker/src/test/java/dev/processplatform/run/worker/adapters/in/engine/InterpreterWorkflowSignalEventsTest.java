package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.CLOSED;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.wrapping;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalListeners;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;

/** Os sinais do processo no workflow: a escuta, o lançamento e a entrega. */
class InterpreterWorkflowSignalEventsTest {

  private static final String RUN = "r-1";

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).findFirst().orElseThrow(() -> new AssertionError(
            "sem efeito " + type.getSimpleName() + ": " + projection));
  }

  private static StepOpened openedAt(String step, Projection projection) {
    return projection.effects().stream()
        .filter(StepOpened.class::isInstance).map(StepOpened.class::cast)
        .filter(found -> found.step().equals(step)).findFirst()
        .orElseThrow(() -> new AssertionError(
            "a etapa " + step + " não abriu: " + projection));
  }

  private static List<String> openedIn(Projection projection) {
    return projection.effects().stream().filter(StepOpened.class::isInstance)
        .map(StepOpened.class::cast).map(StepOpened::step).toList();
  }

  private static DecisionInput complete(StepOpened step) {
    return new DecisionInput("e-" + step.step(), RUN + "." + step.activation(),
        step.activation(), step.step(), DecisionInput.COMPLETE, List.of(),
        Map.of(), null, null);
  }

  private static SignalBroadcast broadcast(String deliveryId, String name) {
    return new SignalBroadcast(deliveryId, name, Map.of("motivo", "chuva"));
  }

  @Test
  void theInterruptingBoundaryCatchesTheBroadcastSignal() {
    Graph drawn = guarded(task("pagar"), catching("b", "pagar", "parada"));

    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      StepOpened pay = openedAt("pagar", started);
      workflow.signalBroadcast(broadcast("d-0", "outro.sinal"));
      workflow.signalBroadcast(broadcast("d-1", STOP));
      Projection caught = rig.activities().nextProjection();

      assertEquals(
          List.of(new SignalListenerView("pagar", "pagar", pay.activation(),
              STOP, new ExceptionView("b", "b", true))),
          effectOf(SignalListeners.class, started).listeners());
      assertEquals(
          new SignalCaught("pagar", "pagar", "b", "b", STOP, true),
          effectOf(SignalCaught.class, caught));
      StepOpened recovery = openedAt("r-b", caught);
      assertEquals(List.of(),
          effectOf(SignalListeners.class, caught).listeners());
      workflow.decide(complete(recovery));
      RunView done = rig.stub(RUN).getResult(RunView.class);
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "signal-broadcast");
    }
  }

  @Test
  void theOuterBoundaryWinsOverTheInnerWaitOnABroadcastSignal() {
    Graph drawn = guarded(wrapping("sp", waiting("w", "parada")),
        catching("b", "sp", "parada"));

    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      SignalWaitStarted wait = effectOf(SignalWaitStarted.class, started);
      workflow.signalBroadcast(broadcast("d-1", STOP));
      Projection caught = rig.activities().nextProjection();

      assertEquals("sp/w", wait.step());
      assertEquals(List.of("sp", "sp/w"),
          effectOf(SignalListeners.class, started).listeners().stream()
              .map(SignalListenerView::step).toList());
      assertEquals(new StepWithdrawn(wait.activation(), "sp/w", "w",
          InterpreterWorkflow.INTERRUPTED),
          effectOf(StepWithdrawn.class, caught));
      assertEquals(new SignalCaught("sp", "sp", "b", "b", STOP, true),
          effectOf(SignalCaught.class, caught));
      assertEquals(List.of("r-b"), openedIn(caught));
    }
  }

  @Test
  void oneBroadcastSignalResolvesEveryWaitInTheSameStep() {
    Graph drawn = parallel(List.of(waiting("w1", "parada"), task("n1")),
        List.of(waiting("w2", "parada"), task("n2")));

    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.signalBroadcast(broadcast("d-1", STOP));
      Projection received = rig.activities().nextProjection();

      assertEquals(List.of("w1", "w2"),
          received.effects().stream().filter(DecisionTaken.class::isInstance)
              .map(DecisionTaken.class::cast).map(DecisionTaken::step)
              .toList());
      assertEquals(List.of("n1", "n2"), openedIn(received));
      assertEquals(RUN + "/signal-received-1", received.cause());
    }
  }

  @Test
  void theRepeatedDeliveryIsAppliedOnce() {
    Graph drawn = guarded(task("pagar"),
        catching("b", "pagar", "parada").with(NodeField.INTERRUPTING, false));

    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened pay = openedAt("pagar", rig.activities().nextProjection());
      workflow.signalBroadcast(broadcast("d-1", STOP));
      Projection first = rig.activities().nextProjection();
      workflow.signalBroadcast(broadcast("d-1", STOP));
      workflow.decide(complete(pay));
      Projection next = rig.activities().nextProjection();

      assertEquals(false, effectOf(SignalCaught.class, first).interrupting());
      assertEquals(List.of(), next.effects().stream()
          .filter(SignalCaught.class::isInstance).toList());
    }
  }

  @Test
  void theThrownSignalIsProjectedAndTheRunGoesOn() {
    Graph drawn = graph(
        List.of(node("s", NodeKind.START), task("pagar"),
            throwing("x", NodeKind.THROW_EVENT, "fechado"), task("enviar"),
            end("e")),
        List.of(link("s", "pagar"), link("pagar", "x"), link("x", "enviar"),
            link("enviar", "e")))
        .withDeclarations(SignalGraphs.declarations());

    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(complete(
          openedAt("pagar", rig.activities().nextProjection())));
      Projection thrown = rig.activities().nextProjection();

      assertEquals(new SignalThrown("x", "x", CLOSED, Map.of()),
          effectOf(SignalThrown.class, thrown));
      openedAt("enviar", thrown);
    }
  }
}
