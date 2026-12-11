package dev.playground.run.worker.adapters.in.engine;

import static dev.playground.process.graph.domain.model.RunGraphs.task;
import static dev.playground.process.graph.domain.model.RunGraphs.withFields;
import static dev.playground.process.graph.domain.model.TestGraphs.around;
import static dev.playground.process.graph.domain.model.TestGraphs.end;
import static dev.playground.process.graph.domain.model.TestGraphs.graph;
import static dev.playground.process.graph.domain.model.TestGraphs.link;
import static dev.playground.process.graph.domain.model.TestGraphs.node;
import static dev.playground.run.worker.adapters.in.engine.WorkflowRig.CAUSE;
import static dev.playground.run.worker.adapters.in.engine.WorkflowRig.CORRELATION;
import static dev.playground.run.worker.adapters.in.engine.WorkflowRig.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.process.graph.domain.model.CalledProcess;
import dev.playground.process.graph.domain.model.Graph;
import dev.playground.process.graph.domain.model.Node;
import dev.playground.process.graph.domain.model.NodeField;
import dev.playground.process.graph.domain.model.NodeKind;
import dev.playground.process.graph.domain.model.RunGraphs;
import dev.playground.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.playground.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.playground.run.worker.adapters.in.engine.EffectView.MilestoneReached;
import dev.playground.run.worker.adapters.in.engine.EffectView.MilestoneSettled;
import dev.playground.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InterpreterWorkflowTest {

  private static final String MILESTONE = "Em análise";

  static DecisionInput complete(String eventId, String activation,
      String step) {
    return new DecisionInput(eventId, "r-1." + activation, activation, step,
        DecisionInput.COMPLETE, List.of(), Map.of(), null, null);
  }

  private static String refusalOf(Runnable decision) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, decision::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
  }

  private static StepOpened firstOpened(Projection projection) {
    return assertInstanceOf(StepOpened.class, projection.effects().get(0));
  }

  @Test
  void loadsTheVersionAndProjectsTheFirstStepWithItsForm() {
    Graph drawing = around(
        withFields(task("t"), RunGraphs.required("f", "text")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      rig.start("r-1", List.of());

      Projection first = rig.activities().nextProjection();

      assertEquals(List.of(new VersionRequest(WORKSPACE, "p-buy", 2)),
          rig.activities().loads());
      assertEquals(CAUSE, first.cause());
      assertEquals(CORRELATION, first.correlationId());
      StepOpened opened = firstOpened(first);
      assertEquals("t", opened.step());
      assertEquals("task", opened.form().kind());
      assertEquals("complete", opened.form().resolution());
      assertEquals(List.of(new FieldView("f", "Campo f", "text", true,
          List.of())), opened.form().fields());
    }
  }

  @Test
  void eachProjectionCarriesTheStateOfEachStepAfterTheStep() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      Projection first = rig.activities().nextProjection();

      workflow.decide(complete("e-1", firstOpened(first).activation(), "t"));
      Projection last = rig.activities().nextProjection();

      assertEquals(Map.of("s", "done", "t", "active"),
          first.steps().states());
      assertEquals(1, first.steps().takenExits().size());
      assertEquals(Map.of("s", "done", "t", "done", "e", "done"),
          last.steps().states());
      assertEquals(2, last.steps().takenExits().size());
    }
  }

  @Test
  void eachProjectionCarriesTheDataOfEachStepAndTheValuesTheFieldsStartWith() {
    Graph drawing = graph(List.of(node("s", NodeKind.START),
        withFields(task("a"), RunGraphs.field("f", "text")),
        withFields(task("b"),
            RunGraphs.field("total", "number").withInitial("2.0 * 500.0")),
        end("e")), List.of(link("s", "a"), link("a", "b"), link("b", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened first = firstOpened(rig.activities().nextProjection());

      workflow.decide(new DecisionInput("e-1", "r-1." + first.activation(),
          first.activation(), "a", DecisionInput.COMPLETE, List.of(),
          Map.of("f", "Reposição"), "Urgente", null));
      Projection next = rig.activities().nextProjection();

      StepStatesView.StepDataView decided = next.steps().data().get("a");
      assertEquals(Map.of("campo_f", "Reposição"), decided.values());
      assertEquals("Urgente", decided.note());
      StepOpened second = assertInstanceOf(StepOpened.class,
          next.effects().get(1));
      assertEquals(Map.of("total", "1000"), second.form().initialValues());
    }
  }

  @Test
  void aDecisionOnTheLastStepClosesItAndFinishesTheRun() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      workflow.decide(complete("e-1", opened.activation(), "t"));
      Projection next = rig.activities().nextProjection();

      assertEquals("e-1", next.cause());
      assertEquals(new DecisionTaken(opened.activation(), "t", "t",
          List.of()), next.effects().get(0));
      EffectView.Finished finished = assertInstanceOf(
          EffectView.Finished.class, next.effects().get(1));
      assertEquals("completed", finished.outcomeKind());
      RunView done = rig.stub("r-1").getResult(RunView.class);
      assertEquals(RunView.COMPLETED, done.status());
      assertEquals("completed", done.outcomeKind());
    }
  }

  @Test
  void theChoiceClosesTheStepWithTheExitTaken() {
    Node approval = node("ok", NodeKind.APPROVAL);
    Graph drawing = graph(List.of(node("s", NodeKind.START), approval,
        task("pay"), end("e")),
        List.of(link("s", "ok"), link("ok", "approved", "pay"),
            link("ok", "rejected", "e"), link("pay", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      workflow.decide(new DecisionInput("e-1", "r-1." + opened.activation(),
          opened.activation(), "ok", DecisionInput.CHOOSE,
          List.of("approved"), Map.of(), null, null));
      Projection next = rig.activities().nextProjection();

      assertEquals(new DecisionTaken(opened.activation(), "ok", "ok",
          List.of("approved")), next.effects().get(0));
      assertEquals("pay", assertInstanceOf(StepOpened.class,
          next.effects().get(1)).step());
    }
  }

  @Test
  void refusesTheDecisionTheStepNoLongerWaitsForOrThatDoesNotServeIt() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      assertEquals(Decisions.STEP_ALREADY_RESOLVED, refusalOf(
          () -> workflow.decide(complete("e-1", "token-99", "t"))));
      assertEquals(Decisions.INVALID_DECISION, refusalOf(
          () -> workflow.decide(new DecisionInput("e-2", "r-1.x",
              opened.activation(), "t", DecisionInput.CHOOSE,
              List.of("out"), Map.of(), null, null))));
    }
  }

  @Test
  void refusesDecisionsWhilePausedAndTakesThemAfterResuming() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      workflow.pause();
      workflow.pause();
      EngineResult paused = rig.activities().nextResult();
      assertEquals(Decisions.RUN_PAUSED, refusalOf(() -> workflow
          .decide(complete("e-1", opened.activation(), "t"))));
      assertTrue(workflow.view().paused());
      workflow.resume();
      workflow.resume();
      EngineResult running = rig.activities().nextResult();
      workflow.decide(complete("e-2", opened.activation(), "t"));

      assertEquals(EngineResult.PAUSED, paused.state());
      assertEquals("r-1/paused-1", paused.key());
      assertEquals(EngineResult.RUNNING, running.state());
      assertEquals("r-1/running-2", running.key());
      assertEquals("e-2", rig.activities().nextProjection().cause());
    }
  }

  @Test
  void projectsUpToALinkedMilestoneAndGoesOnOnlyAfterTheBoardAnswers() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    try (WorkflowRig rig = WorkflowRig.of(around(marked))) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));

      Projection first = rig.activities().nextProjection();
      assertEquals(List.of(new MilestoneReached("milestone-1", "t", "t",
          MILESTONE)), first.effects());
      workflow.milestoneAnswered(new MilestoneAnswer("e-applied", MILESTONE,
          "applied", "col-1", null));
      Projection settled = rig.activities().nextProjection();
      workflow.milestoneAnswered(new MilestoneAnswer("e-applied", MILESTONE,
          "applied", "col-1", null));
      workflow.decide(complete("e-1",
          assertInstanceOf(StepOpened.class, settled.effects().get(1))
              .activation(),
          "t"));

      assertEquals("e-applied", settled.cause());
      assertEquals(new MilestoneSettled("milestone-1", MILESTONE, "applied",
          "col-1", null), settled.effects().get(0));
      assertEquals("e-1", rig.activities().nextProjection().cause());
    }
  }

  @Test
  void aRefusedMilestoneAlsoLetsTheProcessGoOn() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    try (WorkflowRig rig = WorkflowRig.of(around(marked))) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();

      workflow.milestoneAnswered(new MilestoneAnswer("e-refused", MILESTONE,
          MilestoneAnswer.REFUSED, "col-1", "column_removed"));

      Projection settled = rig.activities().nextProjection();
      assertEquals(new MilestoneSettled("milestone-1", MILESTONE,
          MilestoneAnswer.REFUSED, "col-1", "column_removed"),
          settled.effects().get(0));
      assertInstanceOf(StepOpened.class, settled.effects().get(1));
    }
  }

  @Test
  void aMilestoneTheBindingDoesNotLinkDoesNotWait() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    try (WorkflowRig rig = WorkflowRig.of(around(marked))) {
      rig.start("r-1", List.of());

      Projection first = rig.activities().nextProjection();

      assertEquals(1, first.effects().size());
      assertInstanceOf(StepOpened.class, first.effects().get(0));
    }
  }

  @Test
  void aDecisionThatArrivesAfterAnotherResolvedTheStepIsRejected() {
    Node marked = task("tb").with(NodeField.MILESTONE, MILESTONE);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), marked, end("e"), end("f")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "e"), link("tb", "f")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      StepOpened ta = firstOpened(rig.activities().nextProjection());

      workflow.decide(complete("e-1", ta.activation(), "ta"));
      workflow.decide(complete("e-2", ta.activation(), "ta"));
      workflow.milestoneAnswered(new MilestoneAnswer("e-applied", MILESTONE,
          "applied", "col-1", null));

      assertEquals("e-applied", rig.activities().nextProjection().cause());
      assertEquals("e-1", rig.activities().nextProjection().cause());
      assertEquals(new Rejection(WORKSPACE, "r-1", "r-1." + ta.activation(),
          Decisions.STEP_ALREADY_RESOLVED, null, "e-2", CORRELATION),
          rig.activities().nextRejection());
    }
  }

  @Test
  void runsTheVersionThatASubprocessCalls() {
    Node calling = node("sp", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        new CalledProcess("p-sub", "Sub", 1));
    Graph main = around(calling);
    VersionDocuments documents = new VersionDocuments(
        WorkflowRig.document(main),
        List.of(new VersionDocuments.CalledVersion("p-sub", 1,
            WorkflowRig.document(around(task("it"))))));
    try (WorkflowRig rig = new WorkflowRig(documents)) {
      rig.start("r-1", List.of());

      StepOpened opened = firstOpened(rig.activities().nextProjection());

      assertEquals("sp/it", opened.step());
    }
  }

  @Test
  void closesWithFailureWhenTheVersionIsMissingOrUnreadable() {
    try (WorkflowRig missing = new WorkflowRig(VersionDocuments.missing());
        WorkflowRig broken = new WorkflowRig(
            new VersionDocuments("{", List.of()));
        WorkflowRig startless = WorkflowRig
            .of(graph(List.of(task("t")), List.of()))) {
      missing.start("r-1", List.of());
      broken.start("r-2", List.of());
      startless.start("r-3", List.of());

      EngineResult gone = missing.activities().nextResult();
      assertEquals(EngineResult.CLOSED, gone.state());
      assertEquals(EngineResult.FAILED, gone.closingCause());
      assertEquals(InterpreterWorkflow.VERSION_MISSING, gone.reason());
      assertEquals("r-1/failed", gone.key());
      assertEquals("O documento da versão não é JSON.",
          broken.activities().nextResult().reason());
      assertEquals("O processo não tem um bloco Início.",
          startless.activities().nextResult().reason());
      RunView failed = missing.stub("r-1").getResult(RunView.class);
      assertEquals(RunView.FAILED, failed.status());
      assertEquals(InterpreterWorkflow.VERSION_MISSING, failed.reason());
    }
  }

  @Test
  void cancellingClosesTheProjectionAsCancelled() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      rig.start("r-1", List.of());
      rig.activities().nextProjection();

      rig.stub("r-1").cancel();

      EngineResult cancelled = rig.activities().nextResult();
      assertEquals(EngineResult.CANCELLED, cancelled.closingCause());
      assertEquals("r-1/cancelled", cancelled.key());
      WorkflowStub run = rig.stub("r-1");
      assertThrows(WorkflowFailedException.class,
          () -> run.getResult(RunView.class));
    }
  }

  @Test
  void refusesADecisionAndIgnoresThePauseBeforeTheGraphIsLoaded() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      rig.activities().holdLoads();
      RunWorkflow workflow = rig.start("r-1", List.of());

      RunView starting = workflow.view();
      workflow.pause();
      String refused = refusalOf(
          () -> workflow.decide(complete("e-1", "token-1", "t")));
      rig.activities().releaseLoads();
      rig.activities().nextProjection();

      assertEquals(RunView.STARTING, starting.status());
      assertEquals(Decisions.STEP_ALREADY_RESOLVED, refused);
      assertFalse(workflow.view().paused());
    }
  }

  @Test
  void raisingTheExceptionClosesTheStepWithTheExceptionTaken() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), task("t"),
            RunGraphs.exception("x", "t"), task("tx"), end("e")),
        List.of(link("s", "t"), link("t", "e"), link("x", "tx"),
            link("tx", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      workflow.decide(new DecisionInput("e-1", "r-1." + opened.activation(),
          opened.activation(), "t", DecisionInput.RAISE, List.of(), Map.of(),
          "sem verba", "x"));
      Projection next = rig.activities().nextProjection();

      assertEquals(new DecisionTaken(opened.activation(), "t", "t",
          List.of("x")), next.effects().get(0));
      assertEquals("tx", assertInstanceOf(StepOpened.class,
          next.effects().get(1)).step());
    }
  }

  @Test
  void raisingANonInterruptingExceptionKeepsTheStepOpenWithoutWithdrawal() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), task("t"),
            RunGraphs.exception("x", "t").with(NodeField.INTERRUPTING, false),
            task("tx"), end("e")),
        List.of(link("s", "t"), link("t", "e"), link("x", "tx"),
            link("tx", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      workflow.decide(new DecisionInput("e-1", "r-1." + opened.activation(),
          opened.activation(), "t", DecisionInput.RAISE, List.of(), Map.of(),
          null, "x"));
      Projection next = rig.activities().nextProjection();

      assertFalse(opened.form().exceptions().get(0).interrupting());
      assertEquals(1, next.effects().size());
      assertEquals("tx", assertInstanceOf(StepOpened.class,
          next.effects().get(0)).step());
      assertTrue(workflow.view().openSteps().containsAll(List.of("t", "tx")));
    }
  }

  @Test
  void anExceptionOnTheSubprocessWithdrawsTheStepsInsideIt() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            RunGraphs.subprocess("sp", around(task("it"))),
            RunGraphs.exception("x", "sp"), task("after"), end("e")),
        List.of(link("s", "sp"), link("sp", "e"), link("x", "after"),
            link("after", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened inside = firstOpened(rig.activities().nextProjection());

      workflow.decide(new DecisionInput("e-1", "r-1.sp", null, "sp",
          DecisionInput.RAISE, List.of(), Map.of(), null, "x"));
      Projection next = rig.activities().nextProjection();

      assertEquals(new EffectView.StepWithdrawn(inside.activation(), "sp/it",
          "it", InterpreterWorkflow.INTERRUPTED), next.effects().get(0));
      assertEquals("after", assertInstanceOf(StepOpened.class,
          next.effects().get(1)).step());
    }
  }

  @Test
  void aStepThatLeavesWithoutAnInterruptionLeftWithTheEndOfItsPath() {
    assertEquals(InterpreterWorkflow.PATH_ENDED,
        InterpreterWorkflow.withdrawalOf(List.of()));
  }

  @Test
  void showsTheStateBeforeTheGraphIsLoadedAndWhileItRuns() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      rig.activities().nextProjection();

      RunView running = workflow.view();

      assertEquals(RunView.RUNNING, running.status());
      assertFalse(running.paused());
      assertEquals(List.of("t"), running.openSteps());
    }
  }
}
