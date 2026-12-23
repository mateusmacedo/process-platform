package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildClosed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;

/**
 * A execução filha (ADR 0043): o subprocesso que chama uma versão publicada
 * inicia um workflow filho, a mãe lê a saída mapeada (CEL) da filha, a filha
 * que falha ou é cancelada abre um incidente na mãe, as duas políticas de
 * cancelamento, a pausa em cascata e o limite de níveis.
 */
class InterpreterWorkflowChildrenTest {

  private static final CalledProcess CALLED = new CalledProcess("p-pay",
      "Pagamento", 3);
  private static final String MOTHER = "r-1";
  private static final String CHILD = "r-1.token-1";

  /**
   * A versão chamada: a tarefa humana "pagar", com o campo "valor" (a chave
   * nas expressões sai do rótulo).
   */
  private static Graph payment() {
    Node pay = RunGraphs.withFields(node("pagar", NodeKind.HUMAN_TASK),
        StepField.of("valor", "Valor", "number"));
    return graph(List.of(node("cs", NodeKind.START), pay, end("ce")),
        List.of(link("cs", "pagar"), link("pagar", "ce")));
  }

  /** O subprocesso "sp" chama a versão e lê o valor pago como "total". */
  private static Node called(String policy) {
    Node subprocess = RunGraphs.subprocess("sp", payment())
        .with(NodeField.CALLED, CALLED).with(NodeField.DATA_OUTPUTS,
            List.of(new DataMapping("o1", "total", "etapas.pagar.valor")));
    return policy == null
        ? subprocess
        : subprocess.with(NodeField.CANCEL_PROPAGATION, policy);
  }

  /** O Início, o subprocesso, a tarefa "after" e o Fim. */
  private static Graph mother(Node subprocess) {
    return graph(
        List.of(node("s", NodeKind.START), subprocess, task("after"),
            end("e")),
        List.of(link("s", subprocess.id()), link(subprocess.id(), "after"),
            link("after", "e")));
  }

  private static WorkflowRig rigOf(Node subprocess) {
    WorkflowRig rig = WorkflowRig.of(mother(subprocess), Semantics.CURRENT);
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        new VersionDocuments(WorkflowRig.document(payment()), List.of(),
            Semantics.CURRENT.number()));
    return rig;
  }

  private static RunWorkflow child(WorkflowRig rig, String childRunId) {
    return rig.client().newWorkflowStub(RunWorkflow.class, childRunId);
  }

  private static DecisionInput pay(String childRunId, String activation,
      double value) {
    return new DecisionInput("e-pay-" + childRunId,
        childRunId + "." + activation, activation, "pagar",
        DecisionInput.COMPLETE, List.of(), Map.of("valor", value), null,
        null);
  }

  private static DecisionInput after(String activation) {
    return new DecisionInput("e-after", MOTHER + "." + activation, activation,
        "after", DecisionInput.COMPLETE, List.of(), Map.of(), null, null);
  }

  private static ResolutionInput resolution(String deliveryId, String kind,
      Map<String, Object> values) {
    return new ResolutionInput(deliveryId, "incident-1", "token-1", kind, null,
        values, null, null, null);
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    for (EffectView effect : projection.effects()) {
      if (type.isInstance(effect)) {
        return type.cast(effect);
      }
    }
    throw new AssertionError("a projeção não tem " + type.getSimpleName()
        + ": " + projection.effects());
  }

  private static List<String> resultsOf(WorkflowRig rig) {
    List<String> calls = new ArrayList<>();
    for (Object call : rig.activities().calls()) {
      if (call instanceof EngineResult result) {
        calls.add(result.runId() + " " + result.state());
      }
    }
    return calls;
  }

  /** Começa a mãe e espera a filha parar na tarefa "pagar". */
  private static StepOpened childWaiting(WorkflowRig rig) {
    rig.start(MOTHER, List.of());
    rig.activities().nextProjectionOf(MOTHER);
    return effectOf(StepOpened.class, rig.activities().nextProjectionOf(CHILD));
  }

  /** A filha falha porque a versão chamada não existe mais. */
  private static IncidentOpened childFailed(WorkflowRig rig) {
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        VersionDocuments.missing());
    rig.start(MOTHER, List.of());
    rig.activities().nextProjectionOf(MOTHER);
    return effectOf(IncidentOpened.class,
        rig.activities().nextProjectionOf(MOTHER));
  }

  /**
   * NOTE: o histórico deste cenário é o {@code child-runs} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theMotherReadsTheMappedOutputOfTheChildThatCompletes() {
    try (WorkflowRig rig = rigOf(called(null))) {
      RunWorkflow mother = rig.start(MOTHER, List.of());
      Projection first = rig.activities().nextProjectionOf(MOTHER);
      StepOpened pagar = effectOf(StepOpened.class,
          rig.activities().nextProjectionOf(CHILD));
      child(rig, CHILD).decide(pay(CHILD, pagar.activation(), 30.0));
      rig.activities().nextProjectionOf(CHILD);
      Projection closed = rig.activities().nextProjectionOf(MOTHER);
      StepOpened next = effectOf(StepOpened.class, closed);
      mother.decide(after(next.activation()));
      RunView done = rig.stub(MOTHER).getResult(RunView.class);

      assertEquals(new ChildStarted("token-1", "sp", "sp", CHILD, "p-pay", 3),
          effectOf(ChildStarted.class, first));
      assertEquals(List.of(new ChildRecord(WorkflowRig.WORKSPACE, MOTHER,
          "token-1", CHILD, "p-pay", 3, CHILD + "/recorded",
          WorkflowRig.CORRELATION)), rig.activities().children());
      assertEquals("pagar", pagar.step());
      assertEquals(MOTHER + "/child-closed-token-1", closed.cause());
      assertEquals(new ChildClosed("token-1", CHILD, "completed"),
          closed.effects().get(0));
      assertEquals(Map.of("total", 30.0),
          closed.steps().data().get("sp").values());
      assertEquals("after", next.step());
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(Map.of("total", 30.0), done.data().get("sp"));
      assertEquals(Map.of("pagar", Map.of("valor", 30.0)),
          child(rig, CHILD).view().offered());
      rig.recordHistory(MOTHER, "child-runs");
    }
  }

  @Test
  void theCancelledMotherCancelsTheChildAndClosesOnlyAfterIt() {
    try (WorkflowRig rig = rigOf(called(null))) {
      childWaiting(rig);

      rig.stub(MOTHER).cancel();
      EngineResult childClosed = rig.activities().nextResultOf(CHILD);
      Projection children = rig.activities().nextProjectionOf(MOTHER);
      EngineResult motherClosed = rig.activities().nextResultOf(MOTHER);

      assertEquals("cancelled", childClosed.closingCause());
      assertEquals(MOTHER + "/children-cancelled", children.cause());
      assertEquals(List.of(new ChildClosed("token-1", CHILD, "cancelled")),
          children.effects());
      assertEquals("cancelled", motherClosed.closingCause());
      assertEquals(List.of(CHILD + " closed", MOTHER + " closed"),
          resultsOf(rig));
    }
  }

  @Test
  void theChildThatLetsFinishKeepsGoingAfterTheMotherIsCancelled() {
    try (WorkflowRig rig = rigOf(called("let-finish"))) {
      StepOpened pagar = childWaiting(rig);

      rig.stub(MOTHER).cancel();
      EngineResult motherClosed = rig.activities().nextResultOf(MOTHER);
      child(rig, CHILD).decide(pay(CHILD, pagar.activation(), 10.0));
      RunView childDone = rig.stub(CHILD).getResult(RunView.class);

      assertEquals("cancelled", motherClosed.closingCause());
      assertEquals(RunView.COMPLETED, childDone.status());
      assertEquals(List.of(MOTHER + " closed"), resultsOf(rig));
    }
  }

  @Test
  void aChildThatFailsOpensAnIncidentInTheMotherWithTheOutputsToConfirm() {
    try (WorkflowRig rig = rigOf(called(null))) {
      IncidentOpened incident = childFailed(rig);
      EngineResult childClosed = rig.activities().nextResultOf(CHILD);

      assertEquals("failed", childClosed.closingCause());
      assertEquals(RunDocuments.VERSION_MISSING, childClosed.reason());
      assertEquals("token-1", incident.activation());
      assertEquals("incident-1", incident.incident());
      assertEquals(EffectViews.CHILD_FAILED, incident.cause());
      assertEquals("subprocess", incident.form().kind());
      assertEquals("complete", incident.form().resolution());
      assertEquals(List.of(new EffectView.FieldView("total", "total", "text",
          false, List.of(), null, null, null, null, null)),
          incident.form().fields());
    }
  }

  @Test
  void theRetryOfAFailedChildStartsAnotherChild() {
    try (WorkflowRig rig = rigOf(called(null))) {
      childFailed(rig);
      rig.activities().version(CALLED.definitionId(), CALLED.version(),
          new VersionDocuments(WorkflowRig.document(payment()), List.of(),
              Semantics.CURRENT.number()));

      rig.client().newWorkflowStub(RunWorkflow.class, MOTHER)
          .resolveIncident(resolution("evt-retry", "retry", Map.of()));
      Projection retried = rig.activities().nextProjectionOf(MOTHER);
      StepOpened pagar = effectOf(StepOpened.class,
          rig.activities().nextProjectionOf("r-1.token-2"));

      assertEquals(new IncidentResolved("token-1", "incident-1", "retry"),
          retried.effects().get(0));
      assertEquals(new ChildStarted("token-2", "sp", "sp", "r-1.token-2",
          "p-pay", 3), retried.effects().get(1));
      assertEquals("pagar", pagar.step());
      assertEquals(2, rig.activities().children().size());
    }
  }

  @Test
  void theSkipOfAFailedChildMovesOnWithoutTheOutputs() {
    try (WorkflowRig rig = rigOf(called(null))) {
      childFailed(rig);

      rig.client().newWorkflowStub(RunWorkflow.class, MOTHER)
          .resolveIncident(resolution("evt-skip", "skip", Map.of()));
      Projection skipped = rig.activities().nextProjectionOf(MOTHER);

      assertEquals(new IncidentResolved("token-1", "incident-1", "skip"),
          skipped.effects().get(0));
      assertEquals("after", effectOf(StepOpened.class, skipped).step());
      assertEquals(Map.of(), skipped.steps().data().get("sp").values());
    }
  }

  @Test
  void theConfirmationOfAFailedChildMovesOnWithTheValuesOfTheOutputs() {
    try (WorkflowRig rig = rigOf(called(null))) {
      childFailed(rig);

      rig.client().newWorkflowStub(RunWorkflow.class, MOTHER).resolveIncident(
          resolution("evt-confirm", "confirm", Map.of("total", "30")));
      Projection confirmed = rig.activities().nextProjectionOf(MOTHER);

      assertEquals(new IncidentResolved("token-1", "incident-1", "confirm"),
          confirmed.effects().get(0));
      assertEquals("after", effectOf(StepOpened.class, confirmed).step());
      assertEquals(Map.of("total", "30"),
          confirmed.steps().data().get("sp").values());
    }
  }

  @Test
  void aCancelledChildOpensAnIncidentInTheMother() {
    try (WorkflowRig rig = rigOf(called(null))) {
      childWaiting(rig);

      rig.stub(CHILD).cancel();
      Projection opened = rig.activities().nextProjectionOf(MOTHER);

      assertEquals(new ChildClosed("token-1", CHILD, "cancelled"),
          opened.effects().get(0));
      assertEquals(EffectViews.CHILD_FAILED,
          effectOf(IncidentOpened.class, opened).cause());
      assertEquals("cancelled",
          rig.activities().nextResultOf(CHILD).closingCause());
    }
  }

  @Test
  void theMotherPausesOnlyWhenTheChildPausesAndResumesTheChildToo() {
    try (WorkflowRig rig = rigOf(called(null))) {
      StepOpened pagar = childWaiting(rig);
      RunWorkflow mother = rig.client().newWorkflowStub(RunWorkflow.class,
          MOTHER);

      mother.pause();
      EngineResult childPaused = rig.activities().nextResultOf(CHILD);
      EngineResult motherPaused = rig.activities().nextResultOf(MOTHER);
      mother.childPaused("r-other");
      mother.resume();
      EngineResult motherRunning = rig.activities().nextResultOf(MOTHER);
      EngineResult childRunning = rig.activities().nextResultOf(CHILD);
      child(rig, CHILD).decide(pay(CHILD, pagar.activation(), 5.0));
      rig.activities().nextProjectionOf(CHILD);
      Projection closed = rig.activities().nextProjectionOf(MOTHER);

      assertEquals(EngineResult.PAUSED, childPaused.state());
      assertEquals(EngineResult.PAUSED, motherPaused.state());
      assertEquals(EngineResult.RUNNING, motherRunning.state());
      assertEquals(EngineResult.RUNNING, childRunning.state());
      assertEquals(List.of(CHILD + " paused", MOTHER + " paused"),
          resultsOf(rig).subList(0, 2));
      assertEquals(Map.of("total", 5.0),
          closed.steps().data().get("sp").values());
    }
  }

  @Test
  void aChildPausedBeforeItLoadsTheVersionPausesAtTheStart() {
    try (WorkflowRig rig = rigOf(called(null))) {
      rig.activities().holdLoadsOf(CALLED.definitionId(), CALLED.version());
      RunWorkflow mother = rig.start(MOTHER, List.of());
      rig.activities().nextProjectionOf(MOTHER);

      mother.pause();
      rig.activities().releaseLoadsOf(CALLED.definitionId(),
          CALLED.version());
      EngineResult childPaused = rig.activities().nextResultOf(CHILD);
      EngineResult motherPaused = rig.activities().nextResultOf(MOTHER);
      mother.resume();
      rig.activities().nextResultOf(CHILD);
      Projection released = rig.activities().nextProjectionOf(CHILD);

      assertEquals(EngineResult.PAUSED, childPaused.state());
      assertEquals(EngineResult.PAUSED, motherPaused.state());
      assertEquals("pagar", effectOf(StepOpened.class, released).step());
    }
  }

  @Test
  void aChildBeyondTheLimitOfLevelsFailsAtTheStart() {
    try (WorkflowRig rig = rigOf(called(null))) {
      RunWorkflow deep = rig.client().newWorkflowStub(RunWorkflow.class,
          WorkflowOptions.newBuilder().setWorkflowId("r-deep")
              .setTaskQueue(WorkflowRig.QUEUE).build());
      WorkflowClient.start(deep::run, new RunInput(WorkflowRig.WORKSPACE,
          "r-deep", "p-buy", 2, List.of(), WorkflowRig.CAUSE,
          WorkflowRig.CORRELATION, null, 6));

      EngineResult failed = rig.activities().nextResultOf("r-deep");

      assertEquals("failed", failed.closingCause());
      assertEquals(InterpreterWorkflow.TOO_DEEP, failed.reason());
      assertTrue(rig.activities().loads().isEmpty());
    }
  }

  @Test
  void theFirstSemanticsRunsTheCalledSubprocessInsideTheMother() {
    try (WorkflowRig rig = WorkflowRig.of(mother(called(null)))) {
      rig.start(MOTHER, List.of());

      Projection first = rig.activities().nextProjectionOf(MOTHER);

      assertEquals("sp/pagar", effectOf(StepOpened.class, first).step());
      assertTrue(rig.activities().children().isEmpty());
    }
  }

  @Test
  void anExceptionThatTakesTheChildStepOutCancelsTheChild() {
    Graph box = graph(List.of(node("bs", NodeKind.START), called(null),
        end("be")), List.of(link("bs", "sp"), link("sp", "be")));
    Graph flow = graph(
        List.of(node("s", NodeKind.START), RunGraphs.subprocess("box", box),
            RunGraphs.exception("x", "box"), task("after"), end("e1"),
            end("e2")),
        List.of(link("s", "box"), link("box", "e1"), link("x", "after"),
            link("after", "e2")));
    try (WorkflowRig rig = WorkflowRig.of(flow, Semantics.CURRENT)) {
      rig.activities().version(CALLED.definitionId(), CALLED.version(),
          new VersionDocuments(WorkflowRig.document(payment()), List.of(),
              Semantics.CURRENT.number()));
      RunWorkflow mother = rig.start(MOTHER, List.of());
      rig.activities().nextProjectionOf(MOTHER);
      rig.activities().nextProjectionOf("r-1.token-2");

      mother.decide(new DecisionInput("e-raise", "r-1.box", null, "box",
          DecisionInput.RAISE, List.of(), Map.of(), null, "x"));
      Projection raised = rig.activities().nextProjectionOf(MOTHER);
      EngineResult childClosed = rig.activities().nextResultOf("r-1.token-2");

      assertEquals(new StepWithdrawn("token-2", "box/sp", "sp",
          InterpreterWorkflow.INTERRUPTED),
          effectOf(StepWithdrawn.class, raised));
      assertEquals("after", effectOf(StepOpened.class, raised).step());
      assertEquals("cancelled", childClosed.closingCause());
    }
  }

  @Test
  void aChildPausedAloneDoesNotPauseTheMother() {
    try (WorkflowRig rig = rigOf(called(null))) {
      childWaiting(rig);

      child(rig, CHILD).pause();
      EngineResult paused = rig.activities().nextResultOf(CHILD);
      child(rig, CHILD).resume();
      EngineResult running = rig.activities().nextResultOf(CHILD);

      assertEquals(EngineResult.PAUSED, paused.state());
      assertEquals(EngineResult.RUNNING, running.state());
      assertEquals(List.of(CHILD + " paused", CHILD + " running"),
          resultsOf(rig));
    }
  }
}
