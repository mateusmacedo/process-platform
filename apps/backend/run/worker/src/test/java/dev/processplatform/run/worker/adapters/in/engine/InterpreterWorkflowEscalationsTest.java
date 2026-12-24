package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildClosed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationPropagated;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationUnresolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.client.WorkflowFailedException;

/**
 * As escalações BPMN no workflow (ADR 0043, semântica 4): a captura que
 * interrompe e a que não interrompe, a escalação sem captura e a que a
 * execução filha entrega à mãe no momento do lançamento.
 */
class InterpreterWorkflowEscalationsTest {

  private static final String RUN = "r-1";
  private static final String CHILD = "r-1.token-1";
  private static final CalledProcess CALLED = new CalledProcess("p-pay",
      "Pagamento", 3);
  private static final String CODE = EscalationGraphs.LIMIT_CODE;
  private static final String NAME = "AcimaDoLimite";

  private static Node throwing(String id, NodeKind kind) {
    return EscalationGraphs.throwing(id, kind, "limite");
  }

  private static Node catching(String parentId) {
    return EscalationGraphs.catching("b", parentId, "limite");
  }

  /** A tarefa "pagar", o lançamento "x" e a tarefa "enviar". */
  private static Graph paymentFlow() {
    return graph(
        List.of(node("cs", NodeKind.START), task("pagar"),
            throwing("x", NodeKind.THROW_EVENT), task("enviar"), end("ce")),
        List.of(link("cs", "pagar"), link("pagar", "x"), link("x", "enviar"),
            link("enviar", "ce")));
  }

  /** A tarefa "pagar" e o Fim "x", que lança a escalação. */
  private static Graph endingFlow() {
    return graph(
        List.of(node("cs", NodeKind.START), task("pagar"),
            throwing("x", NodeKind.END)),
        List.of(link("cs", "pagar"), link("pagar", "x")));
  }

  private static Node calling(Graph called) {
    return RunGraphs.subprocess("sp", called).with(NodeField.CALLED, CALLED);
  }

  private static WorkflowRig motherRig(Graph called, Node... boundaries) {
    WorkflowRig rig = WorkflowRig.of(
        EscalationGraphs.guarded(calling(called), boundaries),
        Semantics.CURRENT);
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        new VersionDocuments(
            WorkflowRig.document(
                called.withDeclarations(EscalationGraphs.declarations())),
            List.of(), Semantics.CURRENT.number()));
    return rig;
  }

  private static DecisionInput complete(String runId, StepOpened step) {
    return new DecisionInput("e-" + runId + "-" + step.step(),
        runId + "." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), Map.of(), null, null);
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).findFirst().orElseThrow(() -> new AssertionError(
            "sem efeito " + type.getSimpleName() + ": " + projection));
  }

  /** Conclui a tarefa "pagar" da filha e devolve o passo que ela projeta. */
  private static Projection payInTheChild(WorkflowRig rig) {
    StepOpened pay = effectOf(StepOpened.class,
        rig.activities().nextProjectionOf(CHILD));
    rig.client().newWorkflowStub(RunWorkflow.class, CHILD)
        .decide(complete(CHILD, pay));
    return rig.activities().nextProjectionOf(CHILD);
  }

  @Test
  void theThrowWithoutBoundaryIsRecordedAndThePathGoesOn() {
    Graph thrown = paymentFlow()
        .withDeclarations(EscalationGraphs.declarations());

    try (WorkflowRig rig = WorkflowRig.of(thrown, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(complete(RUN,
          effectOf(StepOpened.class, rig.activities().nextProjection())));
      Projection raised = rig.activities().nextProjection();
      workflow.decide(complete(RUN, effectOf(StepOpened.class, raised)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(new EscalationThrown("x", "x", CODE, NAME, "event"),
          effectOf(EscalationThrown.class, raised));
      assertEquals(new EscalationUnresolved("x", "x", CODE, NAME, "event"),
          effectOf(EscalationUnresolved.class, raised));
      assertEquals("enviar", effectOf(StepOpened.class, raised).step());
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(List.of(), done.escalations());
    }
  }

  @Test
  void theInterruptingBoundaryOfTheSubprocessCatchesTheThrow() {
    Graph guarded = EscalationGraphs.guarded(
        EscalationGraphs.escalatingSubprocess("limite"), catching("sp"));

    try (WorkflowRig rig = WorkflowRig.of(guarded, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(complete(RUN,
          effectOf(StepOpened.class, rig.activities().nextProjection())));
      Projection caught = rig.activities().nextProjection();
      workflow.decide(complete(RUN, effectOf(StepOpened.class, caught)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(new EscalationCaught("sp", "sp", "b", "b", CODE, true),
          effectOf(EscalationCaught.class, caught));
      assertEquals("r-b", effectOf(StepOpened.class, caught).step());
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theChildTellsTheMotherWhenItThrowsAndIsCancelledByTheBoundary() {
    try (WorkflowRig rig = motherRig(paymentFlow(), catching("sp"))) {
      RunWorkflow mother = rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      Projection raised = payInTheChild(rig);
      Projection caught = rig.activities().nextProjectionOf(RUN);
      assertThrows(WorkflowFailedException.class,
          () -> rig.stub(CHILD).getResult(RunView.class));
      mother.decide(complete(RUN, effectOf(StepOpened.class, caught)));
      RunView done = rig.stub(RUN).getResult(RunView.class);
      rig.recordHistory(RUN, "escalations");

      assertEquals(new EscalationPropagated(CODE, NAME),
          effectOf(EscalationPropagated.class, raised));
      assertEquals(new EscalationThrown("sp", "sp", CODE, NAME, "child"),
          effectOf(EscalationThrown.class, caught));
      assertEquals(new EscalationCaught("sp", "sp", "b", "b", CODE, true),
          effectOf(EscalationCaught.class, caught));
      assertEquals(InterpreterWorkflow.INTERRUPTED,
          effectOf(StepWithdrawn.class, caught).reason());
      assertEquals("r-b", effectOf(StepOpened.class, caught).step());
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theNonInterruptingBoundaryKeepsTheChildRunning() {
    try (WorkflowRig rig = motherRig(paymentFlow(),
        EscalationGraphs.nonInterrupting(catching("sp")))) {
      RunWorkflow mother = rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      StepOpened ship = effectOf(StepOpened.class, payInTheChild(rig));
      Projection caught = rig.activities().nextProjectionOf(RUN);
      mother.decide(complete(RUN, effectOf(StepOpened.class, caught)));
      rig.activities().nextProjectionOf(RUN);
      rig.client().newWorkflowStub(RunWorkflow.class, CHILD)
          .decide(complete(CHILD, ship));
      rig.activities().nextProjectionOf(CHILD);
      Projection closed = rig.activities().nextProjectionOf(RUN);
      RunView child = rig.stub(CHILD).getResult(RunView.class);

      assertEquals(new EscalationCaught("sp", "sp", "b", "b", CODE, false),
          effectOf(EscalationCaught.class, caught));
      assertEquals(new ChildClosed("token-1", CHILD, "completed"),
          closed.effects().get(0));
      assertEquals("after", effectOf(StepOpened.class, closed).step());
      assertEquals(
          List.of(new RunView.EscalationView(CODE, NAME, Map.of())),
          child.escalations());
    }
  }

  @Test
  void theMotherWithoutBoundaryRecordsTheEscalationOfTheChild() {
    try (WorkflowRig rig = motherRig(paymentFlow())) {
      RunWorkflow mother = rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      mother.childEscalated(new ChildEscalation("r-other", 1,
          new RunView.EscalationView(CODE, NAME, Map.of())));
      payInTheChild(rig);
      Projection recorded = rig.activities().nextProjectionOf(RUN);

      assertEquals(new EscalationUnresolved("sp", "sp", CODE, NAME, "child"),
          effectOf(EscalationUnresolved.class, recorded));
    }
  }

  @Test
  void theEscalationOfTheEndReachesTheMotherBeforeTheEndOfTheChild() {
    try (WorkflowRig rig = motherRig(endingFlow(),
        EscalationGraphs.nonInterrupting(catching("sp")))) {
      rig.start(RUN, List.of());
      rig.activities().nextProjectionOf(RUN);
      payInTheChild(rig);
      Projection caught = rig.activities().nextProjectionOf(RUN);
      Projection closed = rig.activities().nextProjectionOf(RUN);

      assertEquals("r-b", effectOf(StepOpened.class, caught).step());
      assertEquals(new ChildClosed("token-1", CHILD, "completed"),
          closed.effects().get(0));
      assertTrue(closed.effects().stream()
          .noneMatch(EscalationCaught.class::isInstance));
    }
  }
}
