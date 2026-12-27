package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.SignalGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.at;
import static dev.processplatform.process.graph.domain.model.StartGraphs.by;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StartTaken;

/**
 * Por qual Início a execução começa: o do evento que ocorreu, o que alguém
 * escolheu ou o único sem gatilho, e o que ela mostra disso.
 */
class InterpreterWorkflowStartsTest {

  private static final String RUN = "r-1";
  private static final String CLIENT = "Ana Confidencial";
  private static final Map<String, Object> ORDER_DATA = Map.of("numero", 42.0,
      "cliente", CLIENT);

  private static RunInput startingAt(StartPoint point) {
    return WorkflowRig.input(RUN, List.of())
        .startingAt(StartInput.of(point));
  }

  /** O pedido que abre a execução, com os dados guardados, e o Início à mão. */
  private static Graph ordered() {
    return alternatives(capturing(byMessage("sm", "pedido"), "pedido"),
        plain("s"));
  }

  /**
   * NOTE: o histórico deste cenário é o {@code start-points} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theMessageThatStartsTheRunIsToldFirstAndLeavesItsData() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(ordered(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(startingAt(by("sm", ORDER_DATA)));
      Projection started = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("t-sm", started)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(
          new StartTaken("sm", "sm", "message", MessageGraphs.ORDER),
          started.effects().getFirst());
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(Map.of("pedido.numero", 42.0, "pedido.cliente", CLIENT),
          done.data().get("sm"));
      assertTrue(log.messages().stream()
          .noneMatch(line -> line.contains(CLIENT)));
      assertTrue(measures.lines().stream()
          .noneMatch(line -> line.contains(CLIENT)));
      rig.recordHistory(RUN, "start-points");
    }
  }

  private static StartTaken startOf(Graph drawing, StartPoint point,
      String opened) {
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      rig.start(startingAt(point));
      Projection started = rig.activities().nextProjection();

      openedAt(opened, started);
      return effectsOf(StartTaken.class, started).getFirst();
    }
  }

  @Test
  void theSignalTheTimeAndTheChosenStartAreToldByTheirNames() {
    assertEquals(new StartTaken("ss", "ss", "signal", SignalGraphs.STOP),
        startOf(alternatives(bySignal("ss", "parada")),
            by("ss", Map.of("motivo", "chuva")), "t-ss"));
    assertEquals(new StartTaken("st", "st", "timer", null),
        startOf(alternatives(byCycle("st", "R/PT1H")), by("st", Map.of()),
            "t-st"));
    assertEquals(new StartTaken("b", "b", null, null),
        startOf(alternatives(plain("a"), plain("b")), at("b"), "t-b"));
  }

  @Test
  void theOnlyPlainStartIsTakenWithoutAFactWhenNobodyChoseIt() {
    try (WorkflowRig rig = WorkflowRig.of(ordered(), Semantics.CURRENT)) {
      rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();

      openedAt("t-s", started);
      assertEquals(List.of(), effectsOf(StartTaken.class, started));
    }
  }

  private static String reasonOfTheRefusal(Graph drawing, StartPoint point) {
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      rig.start(startingAt(point));
      EngineResult closed = rig.activities().nextResult();

      assertEquals(EngineResult.FAILED, closed.closingCause());
      assertTrue(rig.activities().noProjectionWaiting());
      return closed.reason();
    }
  }

  @Test
  void theStartThatCannotBeTakenClosesTheRunWithTheReason() {
    Graph two = alternatives(plain("a"), plain("b"));
    Graph onlyEvents = alternatives(byMessage("sm", "pedido"));

    assertEquals(RunRefusal.START_NOT_CHOSEN.message(),
        reasonOfTheRefusal(two, StartPoint.unchosen()));
    assertEquals(RunRefusal.ONLY_EVENT_STARTS.message(),
        reasonOfTheRefusal(onlyEvents, StartPoint.unchosen()));
    assertEquals(RunRefusal.START_BY_EVENT.message(),
        reasonOfTheRefusal(onlyEvents, at("sm")));
    assertEquals(RunRefusal.UNKNOWN_START.message(),
        reasonOfTheRefusal(two, at("z")));
    assertEquals(RunRefusal.UNKNOWN_START_EVENT.message(),
        reasonOfTheRefusal(two, by("a", Map.of())));
  }

  /** NOTE: o Início só vale para o primeiro passo da execução. */
  @Test
  void theRenewedHistoryKeepsTheDataOfTheStartAndDoesNotTellItAgain() {
    try (WorkflowRig rig = WorkflowRig.renewable(ordered())) {
      rig.start(startingAt(by("sm", ORDER_DATA)));
      Projection started = rig.activities().nextProjection();
      rig.renew(RUN);
      rig.current(RUN).decide(complete(openedAt("t-sm", started)));
      Projection last = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(1, effectsOf(StartTaken.class, started).size());
      assertEquals(List.of(), effectsOf(StartTaken.class, last));
      assertEquals(2, rig.activities().loadsOf(RUN));
      assertEquals(42.0, done.data().get("sm").get("pedido.numero"));
    }
  }
}
