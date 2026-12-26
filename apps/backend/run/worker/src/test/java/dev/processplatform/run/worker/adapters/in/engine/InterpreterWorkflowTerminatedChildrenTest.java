package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.terminating;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityCancelled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildClosed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CompensationStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ScopeTerminated;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import io.temporal.common.WorkflowExecutionHistory;
import io.temporal.testing.WorkflowReplayer;

/**
 * As execuções filhas do nível que um Fim de término encerra: a de "cancelar
 * junto" encerra sem compensar e é esperada, a de "deixar terminar" segue
 * sozinha, e o pedido repetido não muda nada.
 */
class InterpreterWorkflowTerminatedChildrenTest {

  private static final CalledProcess CALLED = new CalledProcess("p-pay",
      "Pagamento", 3);
  private static final CalledProcess DEEPER = new CalledProcess("p-ship",
      "Entrega", 1);
  private static final String MOTHER = "r-1";
  private static final String LET_FINISH = "let-finish";
  private static final String CHILDREN_LINE = "Término com execuções filhas";
  private static final String ENDED_LINE = "Execução encerrada pelo término da"
      + " mãe";
  private static final String IGNORED_LINE = "Pedido de término da mãe sem"
      + " efeito";
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5,
      "Idempotency-Key", null, true, 120, List.of());

  /** A versão chamada: "reservar", que tem o que desfazer, e "pagar". */
  private static Graph payment() {
    Node reserve = node("reservar", NodeKind.HUMAN_TASK)
        .with(NodeField.COMPENSATION, "Liberar a reserva");
    return graph(
        List.of(node("cs", NodeKind.START), reserve,
            node("pagar", NodeKind.HUMAN_TASK), end("ce")),
        List.of(link("cs", "reservar"), link("reservar", "pagar"),
            link("pagar", "ce")));
  }

  private static Node calling(String id, CalledProcess called,
      String policy) {
    Node subprocess = RunGraphs.subprocess(id, payment())
        .with(NodeField.CALLED, called);
    return policy == null
        ? subprocess
        : subprocess.with(NodeField.CANCEL_PROPAGATION, policy);
  }

  /** A tarefa "aprovar", que leva ao término, ao lado das filhas dadas. */
  private static Graph mother(Node... children) {
    List<Node> approval = List.of(task("aprovar"), terminating("x"));
    return children.length == 1
        ? parallel(approval, List.of(children[0]))
        : parallel(approval, List.of(children[0]), List.of(children[1]));
  }

  private static VersionDocuments versionOf(Graph drawing) {
    return new VersionDocuments(WorkflowRig.document(drawing), List.of(),
        Semantics.CURRENT.number());
  }

  private static WorkflowRig rigOf(Graph mother, Graph called) {
    WorkflowRig rig = WorkflowRig.of(mother, Semantics.CURRENT);
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        versionOf(called));
    return rig;
  }

  private static DecisionInput completeIn(String runId, StepOpened step) {
    return new DecisionInput("e-" + runId + step.activation(),
        runId + "." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), Map.of(), null, null);
  }

  private static String childAt(int index, WorkflowRig rig) {
    return rig.activities().children().get(index).childRunId();
  }

  /** Conclui "reservar" na filha e devolve "pagar" aberta. */
  private static StepOpened reserved(WorkflowRig rig, String childRunId) {
    StepOpened reserve = openedAt("reservar",
        rig.activities().nextProjectionOf(childRunId));
    rig.current(childRunId).decide(completeIn(childRunId, reserve));
    return openedAt("pagar", rig.activities().nextProjectionOf(childRunId));
  }

  /** Refaz o histórico da execução, como o worker que a retoma. */
  private static void replay(WorkflowRig rig, String runId) {
    WorkflowExecutionHistory history = rig.client().fetchHistory(runId);
    assertDoesNotThrow(() -> WorkflowReplayer.replayWorkflowExecution(history,
        InterpreterWorkflow.class));
  }

  private static List<CompensationStarted> compensationsOf(WorkflowRig rig) {
    return rig.activities().calls().stream()
        .filter(Projection.class::isInstance).map(Projection.class::cast)
        .flatMap(projection -> effectsOf(CompensationStarted.class, projection)
            .stream())
        .toList();
  }

  @Test
  void theChildThatCancelsEndsWithoutUndoingAndTheOtherOneGoesOn() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(mother(calling("sp1", CALLED, null),
            calling("sp2", CALLED, LET_FINISH)), payment())) {
      RunWorkflow mother = rig.start(MOTHER, List.of());
      Projection opened = rig.activities().nextProjectionOf(MOTHER);
      String cancelled = childAt(0, rig);
      String free = childAt(1, rig);
      reserved(rig, cancelled);
      StepOpened pay = reserved(rig, free);
      mother.decide(complete(openedAt("aprovar", opened)));
      Projection ended = rig.activities().nextProjectionOf(MOTHER);
      RunView motherDone = rig.stub(MOTHER).getResult(RunView.class);
      EngineResult closed = rig.activities().nextResultOf(cancelled);
      RunView childDone = rig.stub(cancelled).getResult(RunView.class);
      rig.current(free).decide(completeIn(free, pay));
      RunView freeDone = rig.stub(free).getResult(RunView.class);
      replay(rig, MOTHER);
      replay(rig, cancelled);

      assertEquals(List.of(withdrawn("sp1", rig, 0), withdrawn("sp2", rig, 1)),
          effectsOf(StepWithdrawn.class, ended));
      assertEquals(new ScopeTerminated("x", "x", null, null, 2, 0, 0, 0),
          effectOf(ScopeTerminated.class, ended));
      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(Terminations.BY_CALLER, closed.reason());
      assertEquals(RunView.CANCELLED, childDone.status());
      assertEquals(Terminations.BY_CALLER, childDone.reason());
      assertEquals(List.of(), compensationsOf(rig));
      assertEquals(RunView.COMPLETED, motherDone.status());
      assertEquals(RunView.COMPLETED, freeDone.status());
      assertEquals(
          List.of("Término com execuções filhas; as que encerram junto são"
              + " esperadas run=r-1 esperadas=1 seguem=1 operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(CHILDREN_LINE));
      assertEquals(
          List.of("Execução encerrada pelo término da mãe; nada é compensado"
              + " run=" + cancelled + " mãe=r-1 pausada=false compensações=1"
              + " operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith(ENDED_LINE));
    }
  }

  private static StepWithdrawn withdrawn(String step, WorkflowRig rig,
      int index) {
    return new StepWithdrawn(
        rig.activities().children().get(index).parentActivationId(), step,
        step, InterpreterWorkflow.TERMINATED);
  }

  @Test
  void thePausedChildEndsToo() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(mother(calling("sp1", CALLED, null)),
            payment())) {
      RunWorkflow mother = rig.start(MOTHER, List.of());
      Projection opened = rig.activities().nextProjectionOf(MOTHER);
      String child = childAt(0, rig);
      reserved(rig, child);
      rig.current(child).pause();
      EngineResult paused = rig.activities().nextResultOf(child);
      mother.decide(complete(openedAt("aprovar", opened)));
      EngineResult closed = rig.activities().nextResultOf(child);
      RunView motherDone = rig.stub(MOTHER).getResult(RunView.class);

      assertEquals(EngineResult.PAUSED, paused.state());
      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(RunView.COMPLETED, motherDone.status());
      assertTrue(log.messagesStartingWith(ENDED_LINE).getFirst()
          .contains("pausada=true compensações=1"));
    }
  }

  /** A filha do meio repassa o término à dela e cancela a atividade própria. */
  @Test
  void theTerminationReachesTheChildOfTheChildAndItsActivity() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    Graph middle = parallel(List.of(calling("deeper", DEEPER, null)),
        List.of(calling("alone", DEEPER, LET_FINISH)),
        List.of(request("auto")));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.withActivityWorker(
            mother(calling("sp1", CALLED, null)), Semantics.CURRENT,
            worker)) {
      rig.activities().connection(ERP);
      rig.activities().version(CALLED.definitionId(), CALLED.version(),
          versionOf(middle));
      rig.activities().version(DEEPER.definitionId(), DEEPER.version(),
          versionOf(payment()));
      RunWorkflow mother = rig.start(MOTHER, List.of());
      Projection opened = rig.activities().nextProjectionOf(MOTHER);
      String child = childAt(0, rig);
      rig.activities().nextProjectionOf(child);
      String grandchild = childAt(1, rig);
      String alone = childAt(2, rig);
      reserved(rig, grandchild);
      rig.activities().nextProjectionOf(alone);
      worker.nextCall();
      mother.decide(complete(openedAt("aprovar", opened)));
      EngineResult deepest = rig.activities().nextResultOf(grandchild);
      Projection children = rig.activities().nextProjectionOf(child);
      EngineResult closed = rig.activities().nextResultOf(child);
      worker.release();
      rig.stub(MOTHER).getResult(RunView.class);
      RunView aloneNow = rig.current(alone).view();
      replay(rig, child);

      assertEquals(EngineResult.CANCELLED, deepest.closingCause());
      assertEquals(Terminations.BY_CALLER, deepest.reason());
      assertEquals(
          List.of(new ChildClosed(
              rig.activities().children().get(1).parentActivationId(),
              grandchild, EngineResult.CANCELLED)),
          children.effects());
      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(List.of(), effectsOf(ActivityCancelled.class, children));
      assertEquals(1,
          log.messagesStartingWith("Atividade em curso cancelada pelo término")
              .stream().filter(line -> line.contains("run=" + child))
              .filter(line -> line.contains("término=" + MOTHER)).count());
      assertEquals(RunView.RUNNING, aloneNow.status());
      assertEquals(List.of(), compensationsOf(rig));
    }
  }

  @Test
  void theRepeatedRequestChangesNothingAndLeavesALine() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(payment(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(MOTHER, List.of());
      rig.activities().nextProjection();
      rig.activities().holdResults();
      workflow.terminate("r-0");
      workflow.terminate("r-0");
      rig.activities().releaseResults();
      EngineResult closed = rig.activities().nextResult();
      RunView done = rig.stub(MOTHER).getResult(RunView.class);

      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(RunView.CANCELLED, done.status());
      assertEquals(
          Set.of("Pedido de término da mãe sem efeito; ele se repetiu ou a"
              + " execução já encerrava run=r-1 mãe=r-0 operação="
              + WorkflowRig.CORRELATION),
          Set.copyOf(log.messagesStartingWith(IGNORED_LINE)));
    }
  }

  @Test
  void theRequestThatWaitsWhileAnotherStepEndsTheRunChangesNothing() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(
            parallel(List.of(task("t1")), List.of(task("t2"))),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(MOTHER, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.activities().holdProjections();
      workflow.decide(complete(openedAt("t1", opened)));
      rig.activities().awaitProjectionHeld();
      workflow.decide(complete(openedAt("t2", opened)));
      workflow.terminate("r-0");
      rig.activities().releaseProjections();
      RunView done = rig.stub(MOTHER).getResult(RunView.class);

      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(1,
          Set.copyOf(log.messagesStartingWith(IGNORED_LINE)).size());
      assertEquals(List.of(), log.messagesStartingWith(ENDED_LINE));
    }
  }

  @Test
  void theRequestBeforeTheVersionLoadsEndsTheRunAtTheStart() {
    try (WorkflowRig rig = WorkflowRig.of(payment(), Semantics.CURRENT)) {
      rig.activities().holdLoads();
      RunWorkflow workflow = rig.start(MOTHER, List.of());
      workflow.terminate("r-0");
      rig.activities().releaseLoads();
      EngineResult closed = rig.activities().nextResult();
      RunView done = rig.stub(MOTHER).getResult(RunView.class);

      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(Terminations.BY_CALLER, done.reason());
    }
  }
}
