package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildClosed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ChildStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CompensationCompleted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CompensationStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * A compensação no cancelamento (ADR 0043): ordem inversa, uma de cada vez,
 * o fechamento só depois da última, a recusa das outras decisões e a filha
 * cancelada junto com a mãe, que compensa na própria execução.
 */
class InterpreterWorkflowCompensationTest {

  private static final String RUN = "r-1";
  private static final String CARD_ASSIGNEE = "p-card";
  private static final CalledProcess CALLED = new CalledProcess("p-check",
      "Conferência", 4);

  private static Node undoing(Node step, String undo) {
    return step.with(NodeField.COMPENSATION, undo);
  }

  /**
   * "pay" (desfeito pelo papel financeiro), "note" (tarefa, que não
   * compensa), "notify" (desfeito pelo responsável do cartão) e "ship", que
   * fica aberta.
   */
  private static Graph purchase() {
    Node pay = undoing(node("pay", NodeKind.HUMAN_TASK), "Estornar o pagamento")
        .with(NodeField.COMPENSATION_ASSIGNEE,
            new Assignee("role", "financeiro"));
    Node note = undoing(task("note"), "Nada a desfazer");
    Node notify = undoing(node("notify", NodeKind.SEND_MESSAGE),
        "Avisar o cliente");
    return graph(
        List.of(node("s", NodeKind.START), pay, note, notify,
            node("ship", NodeKind.HUMAN_TASK), end("e")),
        List.of(link("s", "pay"), link("pay", "note"),
            link("note", "notify"), link("notify", "ship"),
            link("ship", "e")));
  }

  private static FormView undoForm(String undo) {
    return new FormView("compensation", "complete", List.of(), List.of(),
        List.of(), Map.of(), null, undo);
  }

  private static DecisionInput complete(String eventId, String activation,
      String step) {
    return new DecisionInput(eventId, RUN + "." + activation, activation,
        step, DecisionInput.COMPLETE, List.of(), Map.of(), null, null);
  }

  private static DecisionInput undo(String runId, String eventId,
      String activation, String step) {
    return new DecisionInput(eventId, runId + "." + activation, activation,
        step, DecisionInput.COMPLETE, List.of(), null, null, null);
  }

  private static String refusalOf(Runnable update) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, update::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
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

  /** Conclui a etapa aberta da projeção e devolve a projeção seguinte. */
  private static Projection conclude(WorkflowRig rig, RunWorkflow workflow,
      Projection projection) {
    StepOpened open = effectOf(StepOpened.class, projection);
    workflow.decide(complete("e-" + open.step(), open.activation(),
        open.step()));
    return rig.activities().nextProjectionOf(RUN);
  }

  private static List<String> closingsOf(WorkflowRig rig) {
    List<String> closings = new ArrayList<>();
    for (Object call : rig.activities().calls()) {
      if (call instanceof EngineResult result
          && EngineResult.CLOSED.equals(result.state())) {
        closings.add(result.runId() + " " + result.closingCause());
      }
    }
    return closings;
  }

  /**
   * NOTE: o histórico deste cenário é o {@code compensation} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void undoesTheConcludedStepsFromTheLastOneAndClosesOnlyAfterTheLast() {
    try (WorkflowRig rig = WorkflowRig.of(purchase())) {
      RunWorkflow workflow = rig.start(RUN, List.of(), CARD_ASSIGNEE);
      Projection projection = rig.activities().nextProjectionOf(RUN);
      for (int concluded = 0; concluded < 3; concluded++) {
        projection = conclude(rig, workflow, projection);
      }
      StepOpened ship = effectOf(StepOpened.class, projection);

      rig.stub(RUN).cancel();
      Projection first = rig.activities().nextProjectionOf(RUN);
      String shipRefusal = refusalOf(() -> workflow.decide(complete("e-ship",
          ship.activation(), "ship")));
      workflow.decide(undo(RUN, "e-undo-1", "compensation-1", "notify"));
      Projection second = rig.activities().nextProjectionOf(RUN);
      List<String> closedBeforeTheLast = closingsOf(rig);
      String repeated = refusalOf(() -> workflow.decide(undo(RUN,
          "e-undo-1b", "compensation-1", "notify")));
      workflow.decide(undo(RUN, "e-undo-2", "compensation-2", "pay"));
      Projection third = rig.activities().nextProjectionOf(RUN);
      EngineResult closed = rig.activities().nextResultOf(RUN);

      assertEquals(RUN + "/compensating", first.cause());
      assertEquals(List.of(new CompensationStarted("compensation-1",
          "notify", "notify", undoForm("Avisar o cliente"),
          new AssigneeView("person", CARD_ASSIGNEE))), first.effects());
      assertEquals("e-undo-1", second.cause());
      assertEquals(List.of(
          new CompensationCompleted("compensation-1", "notify"),
          new CompensationStarted("compensation-2", "pay", "pay",
              undoForm("Estornar o pagamento"),
              new AssigneeView("role", "financeiro"))),
          second.effects());
      assertEquals("e-undo-2", third.cause());
      assertEquals(List.of(new CompensationCompleted("compensation-2",
          "pay")), third.effects());
      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(List.of(), closedBeforeTheLast);
      assertEquals(Decisions.RUN_CLOSED, shipRefusal);
      assertEquals(Decisions.STEP_ALREADY_RESOLVED, repeated);
      rig.recordHistory(RUN, "compensation");
    }
  }

  @Test
  void theCompensationOnlyCompletesWithoutValues() {
    try (WorkflowRig rig = WorkflowRig.of(purchase())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection pay = rig.activities().nextProjectionOf(RUN);
      conclude(rig, workflow, pay);
      rig.stub(RUN).cancel();
      CompensationStarted started = effectOf(CompensationStarted.class,
          rig.activities().nextProjectionOf(RUN));

      String chosen = refusalOf(() -> workflow.decide(new DecisionInput(
          "e-choose", RUN + ".compensation-1", "compensation-1", "pay",
          DecisionInput.CHOOSE, List.of("x"), Map.of(), null, null)));
      String withValues = refusalOf(() -> workflow.decide(new DecisionInput(
          "e-values", RUN + ".compensation-1", "compensation-1", "pay",
          DecisionInput.COMPLETE, List.of(), Map.of("nota", "x"), null,
          null)));
      workflow.decide(complete("e-undo", "compensation-1", "pay"));
      EngineResult closed = rig.activities().nextResultOf(RUN);

      assertEquals(new AssigneeView("role", "financeiro"),
          started.assignee());
      assertEquals(Decisions.INVALID_DECISION, chosen);
      assertEquals(Decisions.INVALID_DECISION, withValues);
      assertEquals(EngineResult.CANCELLED, closed.closingCause());
    }
  }

  @Test
  void aStepWithoutWhatToUndoOrNotConcludedByAPersonOpensNoTask() {
    Node pay = undoing(node("pay", NodeKind.HUMAN_TASK), " ");
    Node approve = undoing(node("approve", NodeKind.APPROVAL), "Desaprovar");
    Graph flow = graph(
        List.of(node("s", NodeKind.START), pay, approve, end("e")),
        List.of(link("s", "pay"), link("pay", "approve"),
            link("approve", "e")));
    try (WorkflowRig rig = WorkflowRig.of(flow)) {
      RunWorkflow workflow = rig.start(RUN, List.of(), CARD_ASSIGNEE);
      conclude(rig, workflow, rig.activities().nextProjectionOf(RUN));

      rig.stub(RUN).cancel();
      EngineResult closed = rig.activities().nextResultOf(RUN);

      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(List.of(RUN + " cancelled"), closingsOf(rig));
      assertTrue(noCompensationIn(rig));
    }
  }

  private static boolean noCompensationIn(WorkflowRig rig) {
    for (Object call : rig.activities().calls()) {
      if (call instanceof Projection projection) {
        for (EffectView effect : projection.effects()) {
          if (effect instanceof CompensationStarted) {
            return false;
          }
        }
      }
    }
    return true;
  }

  @Test
  void theStepConfirmedByAnIncidentIsUndoneToo() {
    Node human = undoing(node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.DUE_IN, RunGraphs.hours(2))
        .with(NodeField.ON_EXPIRY, "open-incident"), "Desfazer a conferência");
    Graph flow = graph(
        List.of(node("s", NodeKind.START), human, task("after"), end("e")),
        List.of(link("s", "h"), link("h", "after"), link("after", "e")));
    try (WorkflowRig rig = WorkflowRig.of(flow)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened h = effectOf(StepOpened.class,
          rig.activities().nextProjectionOf(RUN));
      rig.environment().sleep(Duration.ofHours(3));
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjectionOf(RUN));
      workflow.resolveIncident(new ResolutionInput("evt-confirm",
          incident.incident(), h.activation(), ResolutionInput.CONFIRM, null,
          Map.of(), null, null, null));
      rig.activities().nextProjectionOf(RUN);

      rig.stub(RUN).cancel();
      CompensationStarted started = effectOf(CompensationStarted.class,
          rig.activities().nextProjectionOf(RUN));

      assertEquals("h", started.compensationOf());
      assertEquals(undoForm("Desfazer a conferência"), started.form());
    }
  }

  /**
   * A mãe: "pay" (desfeita) e o subprocesso "sp", que chama a versão da
   * filha; a filha: "c-check" (desfeita) e "c-wait", que fica aberta.
   */
  private static WorkflowRig motherAndChild() {
    Graph child = graph(
        List.of(node("cs", NodeKind.START),
            undoing(node("c-check", NodeKind.HUMAN_TASK),
                "Devolver o comprovante"),
            node("c-wait", NodeKind.HUMAN_TASK), end("ce")),
        List.of(link("cs", "c-check"), link("c-check", "c-wait"),
            link("c-wait", "ce")));
    Node subprocess = RunGraphs.subprocess("sp", child)
        .with(NodeField.CALLED, CALLED);
    Graph mother = graph(
        List.of(node("s", NodeKind.START),
            undoing(node("pay", NodeKind.HUMAN_TASK), "Estornar o pagamento"),
            subprocess, end("e")),
        List.of(link("s", "pay"), link("pay", "sp"), link("sp", "e")));
    WorkflowRig rig = WorkflowRig.of(mother, Semantics.CURRENT);
    rig.activities().version(CALLED.definitionId(), CALLED.version(),
        new VersionDocuments(WorkflowRig.document(child), List.of(),
            Semantics.CURRENT.number()));
    return rig;
  }

  @Test
  void theChildCancelledWithTheMotherUndoesItsOwnStepsAndTheMotherWaits() {
    try (WorkflowRig rig = motherAndChild()) {
      RunWorkflow mother = rig.start(RUN, List.of());
      Projection afterPay = conclude(rig, mother,
          rig.activities().nextProjectionOf(RUN));
      String childRunId = effectOf(ChildStarted.class, afterPay)
          .childRunId();
      RunWorkflow child = rig.client().newWorkflowStub(RunWorkflow.class,
          childRunId);
      StepOpened check = effectOf(StepOpened.class,
          rig.activities().nextProjectionOf(childRunId));
      child.decide(undo(childRunId, "e-check", check.activation(),
          "c-check"));
      rig.activities().nextProjectionOf(childRunId);

      rig.stub(RUN).cancel();
      CompensationStarted childUndo = effectOf(CompensationStarted.class,
          rig.activities().nextProjectionOf(childRunId));
      List<String> closedWhileTheChildUndoes = closingsOf(rig);
      child.decide(undo(childRunId, "e-undo-check", "compensation-1",
          "c-check"));
      Projection childrenCancelled = rig.activities().nextProjectionOf(RUN);
      CompensationStarted motherUndo = effectOf(CompensationStarted.class,
          rig.activities().nextProjectionOf(RUN));
      mother.decide(undo(RUN, "e-undo-pay", "compensation-1", "pay"));
      rig.activities().nextResultOf(RUN);

      assertEquals("c-check", childUndo.compensationOf());
      assertEquals(List.of(), closedWhileTheChildUndoes);
      assertEquals(List.of(new ChildClosed(effectOf(ChildStarted.class,
          afterPay).activation(), childRunId, "cancelled")),
          childrenCancelled.effects());
      assertEquals("pay", motherUndo.compensationOf());
      assertEquals(List.of(childRunId + " cancelled", RUN + " cancelled"),
          closingsOf(rig));
    }
  }
}
