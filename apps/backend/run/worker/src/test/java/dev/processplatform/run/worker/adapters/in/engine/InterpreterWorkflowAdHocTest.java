package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * A tarefa avulsa (ADR 0043): abre, sai e é recusada sem mudar o caminho do
 * desenho, e a execução só termina depois da última.
 */
class InterpreterWorkflowAdHocTest {

  private static final String RUN = "r-1";
  private static final String CHILD = RUN + ".token-1";
  private static final String CALL = "Ligar para o cliente";
  private static final String FIRST = "ad-hoc-1";
  private static final String WAITS = "Fluxo terminado com atividade avulsa"
      + " aberta";
  private static final List<AssigneeView> SALES = List
      .of(new AssigneeView("group", "g-vendas"));

  private static AdHocOpening opening(String id, String name) {
    return new AdHocOpening(id, "evt-" + id, name, null, null, SALES);
  }

  private static AdHocCancellation cancellation(String id,
      String activation) {
    return new AdHocCancellation(id, "evt-" + id, activation);
  }

  private static DecisionInput answer(String eventId, String runId,
      String activation) {
    return new DecisionInput(eventId, runId + "." + activation, activation,
        activation, DecisionInput.COMPLETE, List.of(),
        Map.of("answer", "Falei com a cliente."), null, null);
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

  /** Conclui a única etapa do desenho, "t", que leva ao Fim. */
  private static Projection endTheFlow(WorkflowRig rig, RunWorkflow workflow,
      StepOpened step) {
    workflow.decide(
        InterpreterWorkflowTest.complete("e-t", step.activation(), "t"));
    return rig.activities().nextProjection();
  }

  /**
   * NOTE: o histórico deste cenário é o {@code ad-hoc-activity} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theRunEndsOnlyAfterTheAdHocActivityIsAnswered() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(around(task("t")),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened step = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.openAdHocActivity(new AdHocOpening("k-1", "evt-k-1", CALL,
          "Confirme o endereço.", "2026-12-28T12:00:00Z", SALES));
      Projection asked = rig.activities().nextProjection();
      StepOpened opened = effectOf(StepOpened.class, asked);
      Projection ended = endTheFlow(rig, workflow, step);
      RunView waiting = workflow.view();
      workflow.decide(answer("e-1", RUN, opened.activation()));
      Projection answered = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals("evt-k-1", asked.cause());
      assertEquals(FIRST, opened.activation());
      assertEquals(FIRST, opened.step());
      assertEquals(CALL, opened.stepName());
      assertEquals("2026-12-28T12:00:00Z", opened.dueAt());
      assertNull(opened.assignee());
      assertEquals(SALES, opened.candidates());
      assertEquals("ad-hoc", opened.form().kind());
      assertEquals("complete", opened.form().resolution());
      assertEquals("Confirme o endereço.",
          opened.form().brief().instructions());
      assertEquals(List.of("answer", "file"),
          opened.form().fields().stream().map(FieldView::id).toList());
      assertEquals(FileRules.MAX_BYTES,
          opened.form().fields().get(1).file().maxBytes());
      assertEquals(1, ended.effects().size());
      assertEquals(RunView.RUNNING, waiting.status());
      assertNull(waiting.outcomeKind());
      assertEquals(List.of(FIRST), waiting.openSteps());
      assertEquals("e-1", answered.cause());
      assertEquals(new DecisionTaken(FIRST, FIRST, CALL, List.of()),
          answered.effects().get(0));
      assertInstanceOf(EffectView.Finished.class, answered.effects().get(1));
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(List.of(WAITS + "; a execução espera run=" + RUN
          + " avulsas=1 operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith(WAITS));
      rig.recordHistory(RUN, "ad-hoc-activity");
    }
  }

  @Test
  void theCancellationOfTheLastOneLetsTheRunEnd() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened step = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjection();
      endTheFlow(rig, workflow, step);
      workflow.openAdHocActivity(opening("k-2", "Conferir a nota"));
      StepOpened second = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.cancelAdHocActivity(cancellation("k-3", FIRST));
      Projection first = rig.activities().nextProjection();
      List<String> stillOpen = workflow.view().openSteps();
      workflow.cancelAdHocActivity(
          cancellation("k-4", second.activation()));
      Projection last = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals("evt-k-3", first.cause());
      assertEquals(
          List.of(new StepWithdrawn(FIRST, FIRST, CALL, "cancelled")),
          first.effects());
      assertEquals(List.of("ad-hoc-2"), stillOpen);
      assertEquals(new StepWithdrawn("ad-hoc-2", "ad-hoc-2",
          "Conferir a nota", "cancelled"), last.effects().get(0));
      assertInstanceOf(EffectView.Finished.class, last.effects().get(1));
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theFlowFollowsItsOwnPathWhenTheAdHocActivityIsAnsweredFirst() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened step = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjection();
      workflow.decide(answer("e-1", RUN, FIRST));
      Projection answered = rig.activities().nextProjection();
      List<String> stillOpen = workflow.view().openSteps();
      Projection ended = endTheFlow(rig, workflow, step);
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(1, answered.effects().size());
      assertEquals(List.of("t"), stillOpen);
      assertInstanceOf(EffectView.Finished.class,
          ended.effects().getLast());
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void theValidatorsRefuseWhatTheAdHocActivityDoesNotAccept() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjection();
      DecisionInput choice = new DecisionInput("e-0", RUN + "." + FIRST,
          FIRST, FIRST, DecisionInput.CHOOSE, List.of("sim"), Map.of(), null,
          null);

      String chosen = refusalOf(() -> workflow.decide(choice));
      String unknown = refusalOf(() -> workflow
          .cancelAdHocActivity(cancellation("k-2", "ad-hoc-9")));
      WorkflowRig.pauseAndAwait(workflow);
      String openedInThePause = refusalOf(
          () -> workflow.openAdHocActivity(opening("k-3", CALL)));
      String cancelledInThePause = refusalOf(() -> workflow
          .cancelAdHocActivity(cancellation("k-4", FIRST)));
      String answeredInThePause = refusalOf(
          () -> workflow.decide(answer("e-1", RUN, FIRST)));
      workflow.resume();
      rig.activities().nextResult();
      rig.activities().nextResult();
      workflow.decide(answer("e-2", RUN, FIRST));
      rig.activities().nextProjection();
      String repeated = refusalOf(
          () -> workflow.decide(answer("e-3", RUN, FIRST)));

      assertEquals("invalid_decision", chosen);
      assertEquals("activation_not_waiting", unknown);
      assertEquals("run_paused", openedInThePause);
      assertEquals("run_paused", cancelledInThePause);
      assertEquals("run_paused", answeredInThePause);
      assertEquals("step_already_resolved", repeated);
    }
  }

  /** WHY: a mensagem precisa voltar à fila, e não virar recusa do pedido. */
  @Test
  void aRequestBeforeTheVersionLoadsIsNotARefusalOfTheRequest() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      rig.activities().holdLoads();
      RunWorkflow workflow = rig.start(RUN, List.of());

      String early = refusalOf(
          () -> workflow.openAdHocActivity(opening("k-1", CALL)));
      rig.activities().releaseLoads();
      rig.activities().nextProjection();
      workflow.openAdHocActivity(opening("k-2", CALL));

      assertEquals(InterpreterWorkflow.STARTING, early);
      assertEquals(FIRST, effectOf(StepOpened.class,
          rig.activities().nextProjection()).activation());
    }
  }

  @Test
  void theHeldEndCanBePausedAndResumed() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened step = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjection();
      endTheFlow(rig, workflow, step);
      WorkflowRig.pauseAndAwait(workflow);
      EngineResult paused = rig.activities().nextResult();
      workflow.resume();
      EngineResult resumed = rig.activities().nextResult();
      workflow.decide(answer("e-1", RUN, FIRST));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(EngineResult.PAUSED, paused.state());
      assertEquals(EngineResult.RUNNING, resumed.state());
      assertEquals(RunView.COMPLETED, done.status());
    }
  }

  @Test
  void aRequestOnItsWayWhenTheRunIsCancelledIsRejectedAsClosed() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjection();
      rig.activities().holdProjections();
      workflow.openAdHocActivity(opening("k-2", "Conferir a nota"));
      rig.activities().awaitProjectionHeld();

      workflow.openAdHocActivity(opening("k-3", "Avisar o time"));
      workflow.cancelAdHocActivity(cancellation("k-4", FIRST));
      rig.stub(RUN).cancel();
      EngineResult closed = rig.activities().nextResult();
      AdHocRejection opening = rig.activities().nextAdHocRejection();
      AdHocRejection cancelling = rig.activities().nextAdHocRejection();
      rig.activities().releaseProjections();

      assertEquals(EngineResult.CANCELLED, closed.closingCause());
      assertEquals(new AdHocRejection(WorkflowRig.WORKSPACE, RUN, "k-3",
          "Avisar o time", null, "run_closed", "evt-k-3",
          WorkflowRig.CORRELATION), opening);
      assertEquals(new AdHocRejection(WorkflowRig.WORKSPACE, RUN, "k-4", null,
          FIRST, "run_closed", "evt-k-4", WorkflowRig.CORRELATION),
          cancelling);
    }
  }

  @Test
  void whatArrivesAfterTheAdHocActivityLeftIsRejectedByTheWorkflow() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjection();
      rig.activities().holdProjections();
      workflow.openAdHocActivity(opening("k-2", "Conferir a nota"));
      rig.activities().awaitProjectionHeld();

      workflow.decide(answer("e-1", RUN, FIRST));
      workflow.cancelAdHocActivity(cancellation("k-3", FIRST));
      workflow.decide(answer("e-2", RUN, FIRST));
      rig.activities().releaseProjections();
      AdHocRejection cancelling = rig.activities().nextAdHocRejection();
      Rejection repeated = rig.activities().nextRejection();

      assertEquals("activation_not_waiting", cancelling.reason());
      assertEquals("evt-k-3", cancelling.cause());
      assertEquals("step_already_resolved", repeated.reason());
      assertEquals("e-2", repeated.cause());
    }
  }

  /** WHY: o erro sem captura encerra tudo o que a execução filha tinha. */
  @Test
  void theTerminateEndTakesTheOpenAdHocActivityWithIt() {
    Graph terminated = graph(
        List.of(node("s", NodeKind.START), task("t"),
            FlowEventGraphs.terminating("x")),
        List.of(link("s", "t"), link("t", "x")));
    try (WorkflowRig rig = WorkflowRig.of(terminated, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened step = effectOf(StepOpened.class,
          rig.activities().nextProjection());
      workflow.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjection();
      Projection ended = endTheFlow(rig, workflow, step);
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(new StepWithdrawn(FIRST, FIRST, CALL,
          InterpreterWorkflow.TERMINATED),
          effectOf(StepWithdrawn.class, ended));
      assertEquals(
          new EffectView.ScopeTerminated("x", "x", null, null, 1, 0, 0, 0),
          effectOf(EffectView.ScopeTerminated.class, ended));
      assertInstanceOf(EffectView.Finished.class, ended.effects().getLast());
      assertEquals(RunView.COMPLETED, done.status());
      assertTrue(done.openSteps().isEmpty());
    }
  }

  @Test
  void theErrorThatEndsTheChildInterruptsItsAdHocActivity() {
    CalledProcess called = new CalledProcess("p-pay", "Pagamento", 3);
    Graph mother = graph(
        List.of(node("s", NodeKind.START),
            RunGraphs.subprocess("sp", around(task("n")))
                .with(NodeField.CALLED, called),
            end("e")),
        List.of(link("s", "sp"), link("sp", "e")));
    Graph failing = graph(
        List.of(node("s", NodeKind.START), task("t"),
            ErrorGraphs.throwing("x", "estoque")),
        List.of(link("s", "t"), link("t", "x")))
        .withDeclarations(ErrorGraphs.declarations());
    try (WorkflowRig rig = WorkflowRig.of(mother, Semantics.CURRENT)) {
      rig.activities().version(called.definitionId(), called.version(),
          new VersionDocuments(WorkflowRig.document(failing), List.of(),
              Semantics.CURRENT.number()));
      rig.start(RUN, List.of());
      StepOpened step = effectOf(StepOpened.class,
          rig.activities().nextProjectionOf(CHILD));
      RunWorkflow child = rig.client().newWorkflowStub(RunWorkflow.class,
          CHILD);
      child.openAdHocActivity(opening("k-1", CALL));
      rig.activities().nextProjectionOf(CHILD);
      child.decide(new DecisionInput("e-t", CHILD + "." + step.activation(),
          step.activation(), "t", DecisionInput.COMPLETE, List.of(),
          Map.of(), null, null));
      Projection propagated = rig.activities().nextProjectionOf(CHILD);
      RunView done = rig.stub(CHILD).getResult(RunView.class);

      assertEquals(new StepWithdrawn(FIRST, FIRST, CALL,
          InterpreterWorkflow.INTERRUPTED),
          effectOf(StepWithdrawn.class, propagated));
      assertEquals(RunView.COMPLETED, done.status());
      assertTrue(done.openSteps().isEmpty());
    }
  }
}
