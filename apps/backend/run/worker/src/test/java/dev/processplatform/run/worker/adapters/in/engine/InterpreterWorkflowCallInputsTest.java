package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.InputsReceived;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

/**
 * Os dados na chamada de um processo: a filha lê as entradas que a mãe calculou,
 * também depois de recomeçar o histórico, e a mãe lê a saída dela. Só os nomes
 * vão para a linha do tempo e para o log.
 */
class InterpreterWorkflowCallInputsTest {

  private static final CalledProcess CALLED = new CalledProcess("p-pay",
      "Pagamento", 3);
  private static final String MOTHER = "r-1";
  private static final double AMOUNT = 98765.0;
  private static final String LINE = "Execução filha começou com as entradas";

  /** Confere, e o valor recebido decide se o pagamento é alto ou baixo. */
  private static Graph payment() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("alto", "entrada.valor > 1000"),
        branch("baixo", "entrada.valor <= 1000")));
    Node paying = withFields(task("alto"),
        RunGraphs.field("pago", "number").withKey("pago"));
    return graph(
        List.of(node("s", NodeKind.START), task("conferir"), decision, paying,
            task("baixo"), end("e")),
        List.of(link("s", "conferir"), link("conferir", "d"),
            link("d", "alto", "alto"), link("d", "baixo", "baixo"),
            link("alto", "e"), link("baixo", "e")));
  }

  /** O pedido, a chamada com as entradas dadas e a tarefa "after". */
  private static WorkflowRig rigOfTheMother(DataMapping... inputs) {
    Node order = withFields(task("pedido"),
        RunGraphs.field("valor", "number").withKey("valor"));
    Node calling = RunGraphs.subprocess("sp", payment())
        .with(NodeField.CALLED, CALLED)
        .with(NodeField.DATA_INPUTS, List.of(inputs))
        .with(NodeField.DATA_OUTPUTS,
            List.of(new DataMapping("o1", "total", "etapas.alto.pago")));
    WorkflowRig rig = WorkflowRig
        .renewable(sequence(order, calling, task("after")));
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        new VersionDocuments(WorkflowRig.document(payment()), List.of(),
            Semantics.CURRENT.number()));
    return rig;
  }

  private static DataMapping theAmount() {
    return new DataMapping("i1", "valor", "etapas.pedido.valor");
  }

  /** Começa a mãe, responde o pedido e devolve a projeção em que ela chama. */
  private static Projection calledBy(WorkflowRig rig) {
    rig.start(MOTHER, List.of());
    StepOpened order = openedAt("pedido",
        rig.activities().nextProjectionOf(MOTHER));
    rig.current(MOTHER).decide(complete(order, Map.of("valor", AMOUNT)));
    return rig.activities().nextProjectionOf(MOTHER);
  }

  private static String childOf(Projection calling) {
    return effectsOf(EffectView.ChildStarted.class, calling).getFirst()
        .childRunId();
  }

  private static DecisionInput answer(String run, StepOpened step,
      Map<String, Object> values) {
    return new DecisionInput("e-" + run + "." + step.activation(),
        run + "." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), values, null, null);
  }

  /**
   * NOTE: o histórico deste cenário é o {@code call-inputs} do
   * {@link RecordedHistoriesReplayTest}: o da filha.
   */
  @Test
  void theChildReadsTheInputsAndTheMotherReadsTheOutput() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOfTheMother(theAmount())) {
      Projection calling = calledBy(rig);
      String child = childOf(calling);
      Projection first = rig.activities().nextProjectionOf(child);
      rig.current(child)
          .decide(answer(child, openedAt("conferir", first), Map.of()));
      Projection decided = rig.activities().nextProjectionOf(child);
      rig.current(child).decide(answer(child, openedAt("alto", decided),
          Map.of("pago", AMOUNT)));
      Projection returned = rig.activities().nextProjectionOf(MOTHER);

      assertEquals(new InputsReceived(List.of("valor")),
          first.effects().getFirst());
      assertEquals(Map.of("valor", AMOUNT),
          calling.steps().data().get("sp").inputs());
      assertEquals(Map.of("total", AMOUNT),
          returned.steps().data().get("sp").values());
      assertEquals(
          List.of(LINE + " da chamada run=" + child + " entradas=1"
              + " nomes=[valor] operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith(LINE));
      assertTrue(log.messages().stream()
          .noneMatch(line -> line.contains("98765")));
      rig.recordHistory(child, "call-inputs");
    }
  }

  /** WHY: o plano é carregado de novo, e a decisão ainda lê as entradas. */
  @Test
  void theRenewedChildStillReadsTheInputs() {
    try (WorkflowRig rig = rigOfTheMother(theAmount())) {
      String child = childOf(calledBy(rig));
      Projection first = rig.activities().nextProjectionOf(child);
      rig.renew(child);
      rig.current(child)
          .decide(answer(child, openedAt("conferir", first), Map.of()));
      Projection decided = rig.activities().nextProjectionOf(child);

      openedAt("alto", decided);
      assertEquals(List.of(), effectsOf(InputsReceived.class, decided));
      assertEquals(2, rig.activities().loadsOf(child));
    }
  }

  @Test
  void theCallWithoutInputsLeavesTheLineWithZeroAndNoFact() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOfTheMother()) {
      String child = childOf(calledBy(rig));
      Projection first = rig.activities().nextProjectionOf(child);

      assertEquals(List.of(), effectsOf(InputsReceived.class, first));
      assertEquals(
          List.of(LINE + " da chamada run=" + child + " entradas=0 nomes=[]"
              + " operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith(LINE));
    }
  }

  @Test
  void theRunThatNobodyCalledHasNoLineOfInputs() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(payment(), Semantics.CURRENT)) {
      rig.start(MOTHER, List.of());
      rig.activities().nextProjection();

      assertEquals(List.of(), log.messagesStartingWith(LINE));
    }
  }
}
