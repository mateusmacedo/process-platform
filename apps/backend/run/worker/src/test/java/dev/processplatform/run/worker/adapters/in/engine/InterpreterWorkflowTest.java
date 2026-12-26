package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.WorkflowRig.CAUSE;
import static dev.processplatform.run.worker.adapters.in.engine.WorkflowRig.CORRELATION;
import static dev.processplatform.run.worker.adapters.in.engine.WorkflowRig.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneReached;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneSettled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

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

      assertEquals(List.of(new VersionRequest(WORKSPACE, "p-buy", 2,
          "r-1", CORRELATION)),
          rig.activities().loads());
      assertEquals(CAUSE, first.cause());
      assertEquals(CORRELATION, first.correlationId());
      StepOpened opened = firstOpened(first);
      assertEquals("t", opened.step());
      assertEquals("task", opened.form().kind());
      assertEquals("complete", opened.form().resolution());
      assertEquals(List.of(new FieldView("f", "Campo f", "text", true,
          List.of(), null, null, null, null, null)), opened.form().fields());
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
  void theRowsOfAGroupReachTheDataAndTheRuleOfTheNextStep() {
    StepField partners = RunGraphs.required("socios", StepField.GROUP)
        .withFields(List.of(RunGraphs.required("nome", "text"),
            RunGraphs.field("cota", "number"),
            RunGraphs.field("assina", "checkbox")));
    Graph drawing = graph(List.of(node("s", NodeKind.START),
        withFields(task("a"), partners),
        withFields(task("b"), RunGraphs.field("total", "number")
            .withInitial("size(etapas.a.campo_socios)")),
        end("e")), List.of(link("s", "a"), link("a", "b"), link("b", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened first = firstOpened(rig.activities().nextProjection());

      String refused = refusalOf(() -> workflow.decide(new DecisionInput(
          "e-1", "r-1." + first.activation(), first.activation(), "a",
          DecisionInput.COMPLETE, List.of(),
          Map.of("socios", List.of(Map.of("cota", 10))), null, null)));
      workflow.decide(new DecisionInput("e-2", "r-1." + first.activation(),
          first.activation(), "a", DecisionInput.COMPLETE, List.of(),
          Map.of("socios", List.of(
              Map.of("nome", "Ana", "cota", 60.5, "assina", true),
              Map.of("nome", "Beto"))),
          null, null));
      Projection next = rig.activities().nextProjection();

      assertEquals(Decisions.INVALID_DECISION, refused);
      assertEquals(Map.of("campo_socios", List.of(
          Map.of("campo_nome", "Ana", "campo_cota", 60.5, "campo_assina",
              true),
          Map.of("campo_nome", "Beto", "campo_assina", false))),
          next.steps().data().get("a").values());
      StepOpened second = assertInstanceOf(StepOpened.class,
          next.effects().get(1));
      assertEquals(Map.of("total", "2"), second.form().initialValues());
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

  /**
   * Dois ramos que se juntam antes do Fim: {@code ha}, de uma pessoa, com
   * prazo de 1 h, e {@code tb}, com o marco ligado.
   */
  private static Graph milestoneBesideAPersonStep() {
    Node marked = task("tb").with(NodeField.MILESTONE, MILESTONE);
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            dueIn("ha", 1), marked, node("j", NodeKind.PARALLEL_JOIN),
            end("e")),
        List.of(link("s", "p"), link("p", "a", "ha"), link("p", "b", "tb"),
            link("ha", "j"), link("tb", "j"), link("j", "e")));
  }

  private static StepOpened openedIn(List<Projection> projections,
      String step) {
    for (Projection projection : projections) {
      for (EffectView effect : projection.effects()) {
        if (effect instanceof StepOpened opened && opened.step().equals(step)) {
          return opened;
        }
      }
    }
    return fail("nenhuma projeção abriu " + step);
  }

  @Test
  void aRunWithAMilestoneBesideAnotherBranchFinishesAfterTheAnswer() {
    try (WorkflowRig rig = WorkflowRig.of(milestoneBesideAPersonStep())) {
      RunWorkflow workflow = rig.start("r-history", List.of(MILESTONE));
      StepOpened ha = firstOpened(rig.activities().nextProjection());

      workflow.decide(complete("e-1", ha.activation(), "ha"));
      workflow.milestoneAnswered(new MilestoneAnswer("e-applied", MILESTONE,
          "applied", "col-1", null));
      StepOpened tb = openedIn(List.of(rig.activities().nextProjection(),
          rig.activities().nextProjection()), "tb");
      workflow.decide(complete("e-2", tb.activation(), "tb"));

      RunView done = rig.stub("r-history").getResult(RunView.class);
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory("r-history", "milestone-parking");
    }
  }

  private static MilestoneAnswer applied(String eventId, String milestone) {
    return new MilestoneAnswer(eventId, milestone, "applied", "col-1", null);
  }

  @Test
  void anotherBranchIsDecidedAndDispatchesItsNextStepWhileTheMilestoneWaits() {
    Node marked = task("tb").with(NodeField.MILESTONE, MILESTONE);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), task("tc"), marked,
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "tc"), link("tc", "j"), link("tb", "j"),
            link("j", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      Projection first = rig.activities().nextProjection();
      StepOpened ta = firstOpened(first);

      workflow.decide(complete("e-1", ta.activation(), "ta"));
      Projection decided = rig.activities().nextProjection();
      boolean settledBeforeTheAnswer = !rig.activities().noProjectionWaiting();
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      Projection settled = rig.activities().nextProjection();

      assertEquals(2, first.effects().size());
      assertEquals(new MilestoneReached("milestone-1", "tb", "tb", MILESTONE),
          first.effects().get(1));
      assertEquals("e-1", decided.cause());
      assertEquals(new DecisionTaken(ta.activation(), "ta", "ta", List.of()),
          decided.effects().get(0));
      assertEquals("tc", assertInstanceOf(StepOpened.class,
          decided.effects().get(1)).step());
      assertFalse(settledBeforeTheAnswer);
      assertEquals("e-applied", settled.cause());
      assertEquals(new MilestoneSettled("milestone-1", MILESTONE, "applied",
          "col-1", null), settled.effects().get(0));
      assertEquals("tb", assertInstanceOf(StepOpened.class,
          settled.effects().get(1)).step());
      assertEquals("done", settled.steps().states().get("ta"));
      assertEquals("active", settled.steps().states().get("tc"));
    }
  }

  @Test
  void theDueDateOfAnotherBranchExpiresWhileTheMilestoneWaits() {
    Node marked = task("tb").with(NodeField.MILESTONE, MILESTONE);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            dueIn("ha", 1), task("late"), marked,
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ha"), link("p", "b", "tb"),
            link("ha", "j"), link("ha", "expired", "late"),
            link("tb", "j"), link("j", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      StepOpened ha = firstOpened(rig.activities().nextProjection());

      rig.environment().sleep(Duration.ofHours(2));
      Projection expired = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      Projection settled = rig.activities().nextProjection();

      assertEquals("r-1/expired-" + ha.activation(), expired.cause());
      assertEquals(new EffectView.StepWithdrawn(ha.activation(), "ha", "ha",
          InterpreterWorkflow.EXPIRED), expired.effects().get(0));
      assertEquals("late", assertInstanceOf(StepOpened.class,
          expired.effects().get(1)).step());
      assertEquals("e-applied", settled.cause());
      assertEquals("tb", assertInstanceOf(StepOpened.class,
          settled.effects().get(1)).step());
    }
  }

  @Test
  void twoWaitsOfTheSameMilestoneAreSettledInTheOrderTheyStarted() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), task("tb"),
            task("ma").with(NodeField.MILESTONE, MILESTONE),
            task("mb").with(NodeField.MILESTONE, MILESTONE),
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "ma"), link("tb", "mb"), link("ma", "j"),
            link("mb", "j"), link("j", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      Projection first = rig.activities().nextProjection();
      StepOpened ta = firstOpened(first);
      StepOpened tb = assertInstanceOf(StepOpened.class,
          first.effects().get(1));

      workflow.decide(complete("e-1", ta.activation(), "ta"));
      Projection reachedA = rig.activities().nextProjection();
      workflow.decide(complete("e-2", tb.activation(), "tb"));
      Projection reachedB = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied-1", MILESTONE));
      Projection settledA = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied-2", MILESTONE));
      Projection settledB = rig.activities().nextProjection();

      assertEquals(new MilestoneReached("milestone-1", "ma", "ma", MILESTONE),
          reachedA.effects().get(1));
      assertEquals(new MilestoneReached("milestone-2", "mb", "mb", MILESTONE),
          reachedB.effects().get(1));
      assertEquals("milestone-1", assertInstanceOf(MilestoneSettled.class,
          settledA.effects().get(0)).activation());
      assertEquals("ma", assertInstanceOf(StepOpened.class,
          settledA.effects().get(1)).step());
      assertEquals("milestone-2", assertInstanceOf(MilestoneSettled.class,
          settledB.effects().get(0)).activation());
      assertEquals("mb", assertInstanceOf(StepOpened.class,
          settledB.effects().get(1)).step());
    }
  }

  @Test
  void aRepeatedOrUnmatchedAnswerDoesNotProject() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    try (WorkflowRig rig = WorkflowRig.of(around(marked))) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();

      workflow.milestoneAnswered(applied("e-other", "Outro marco"));
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      Projection settled = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      workflow.milestoneAnswered(applied("e-late", MILESTONE));
      StepOpened t = assertInstanceOf(StepOpened.class,
          settled.effects().get(1));
      workflow.decide(complete("e-1", t.activation(), "t"));

      assertEquals("e-applied", settled.cause());
      assertEquals("e-1", rig.activities().nextProjection().cause());
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }

  @Test
  void aMilestoneLaterInTheParkedRestParksAgain() {
    String second = "Em conferência";
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ma").with(NodeField.MILESTONE, MILESTONE),
            task("mb").with(NodeField.MILESTONE, second),
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ma"), link("p", "b", "mb"),
            link("ma", "j"), link("mb", "j"), link("j", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE, second));
      Projection first = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied-1", MILESTONE));
      Projection settledFirst = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied-2", second));
      Projection settledSecond = rig.activities().nextProjection();

      assertEquals(List.of(new MilestoneReached("milestone-1", "ma", "ma",
          MILESTONE)), first.effects());
      assertEquals(3, settledFirst.effects().size());
      assertEquals("ma", assertInstanceOf(StepOpened.class,
          settledFirst.effects().get(1)).step());
      assertEquals(new MilestoneReached("milestone-2", "mb", "mb", second),
          settledFirst.effects().get(2));
      assertEquals(new MilestoneSettled("milestone-2", second, "applied",
          "col-1", null), settledSecond.effects().get(0));
      assertEquals("mb", assertInstanceOf(StepOpened.class,
          settledSecond.effects().get(1)).step());
    }
  }

  @Test
  void aStepThatLeftDuringTheWaitIsNotDispatchedWhenTheAnswerComes() {
    Node marked = task("it").with(NodeField.MILESTONE, MILESTONE);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            RunGraphs.subprocess("sp", around(marked)),
            RunGraphs.exception("x", "sp"), task("tx"), end("e")),
        List.of(link("s", "sp"), link("sp", "e"), link("x", "tx"),
            link("tx", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();

      workflow.decide(new DecisionInput("e-1", "r-1.sp", null, "sp",
          DecisionInput.RAISE, List.of(), Map.of(), null, "x"));
      Projection raised = rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      Projection settled = rig.activities().nextProjection();

      assertEquals("tx", firstOpened(raised).step());
      assertEquals(List.of(new MilestoneSettled("milestone-1", MILESTONE,
          "applied", "col-1", null)), settled.effects());
    }
  }

  /** No histórico gravado antes do {@code pause-gates}. */
  @Test
  void anAnswerThatArrivesWhilePausedIsAppliedRightAway() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    try (WorkflowRig rig = WorkflowRig.beforePauseGates(around(marked))) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();

      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      Projection settled = rig.activities().nextProjection();
      StepOpened t = assertInstanceOf(StepOpened.class,
          settled.effects().get(1));

      assertEquals("e-applied", settled.cause());
      assertTrue(workflow.view().paused());
      assertEquals(Decisions.RUN_PAUSED, refusalOf(
          () -> workflow.decide(complete("e-1", t.activation(), "t"))));
    }
  }

  @Test
  void cancellingWhileTheMilestoneWaitsDropsTheParkedRest() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    try (WorkflowRig rig = WorkflowRig.of(around(marked))) {
      rig.start("r-1", List.of(MILESTONE));
      rig.activities().nextProjection();

      rig.stub("r-1").cancel();
      EngineResult cancelled = rig.activities().nextResult();
      WorkflowStub run = rig.stub("r-1");

      assertEquals(EngineResult.CANCELLED, cancelled.closingCause());
      assertThrows(WorkflowFailedException.class,
          () -> run.getResult(RunView.class));
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }

  @Test
  void aMilestoneOnTheEndHoldsTheClosingUntilTheAnswer() {
    Node marked = end("e").with(NodeField.MILESTONE, MILESTONE);
    Graph drawing = graph(List.of(node("s", NodeKind.START), task("t"),
        marked), List.of(link("s", "t"), link("t", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      StepOpened t = firstOpened(rig.activities().nextProjection());

      workflow.decide(complete("e-1", t.activation(), "t"));
      Projection reached = rig.activities().nextProjection();
      WorkflowExecutionStatus waiting = rig.stub("r-1").describe()
          .getStatus();
      workflow.milestoneAnswered(applied("e-applied", MILESTONE));
      Projection settled = rig.activities().nextProjection();

      assertInstanceOf(MilestoneReached.class, reached.effects().get(1));
      assertEquals(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING,
          waiting);
      assertInstanceOf(MilestoneSettled.class, settled.effects().get(0));
      assertEquals("completed", assertInstanceOf(EffectView.Finished.class,
          settled.effects().get(1)).outcomeKind());
      assertEquals(RunView.COMPLETED,
          rig.stub("r-1").getResult(RunView.class).status());
    }
  }

  @Test
  void aRunThatEndsByAnotherPathLeavesTheParkedRestUnprojected() {
    Node marked = end("f").with(NodeField.MILESTONE, MILESTONE);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), end("e"), marked),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "f"),
            link("ta", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of(MILESTONE));
      Projection first = rig.activities().nextProjection();
      StepOpened ta = firstOpened(first);

      workflow.decide(complete("e-1", ta.activation(), "ta"));
      Projection closing = rig.activities().nextProjection();
      RunView done = rig.stub("r-1").getResult(RunView.class);

      assertInstanceOf(MilestoneReached.class, first.effects().get(1));
      assertInstanceOf(EffectView.Finished.class, closing.effects().get(1));
      assertEquals(RunView.COMPLETED, done.status());
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }

  @Test
  void aDecisionThatArrivesAfterAnotherResolvedTheStepIsRejected() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), task("ta"), task("tb"), end("e")),
        List.of(link("s", "ta"), link("ta", "tb"), link("tb", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened ta = firstOpened(rig.activities().nextProjection());
      workflow.pause();
      rig.activities().nextResult();

      rig.activities().holdResults();
      workflow.resume();
      assertFalse(workflow.view().paused());
      workflow.decide(complete("e-1", ta.activation(), "ta"));
      workflow.decide(complete("e-2", ta.activation(), "ta"));
      rig.activities().releaseResults();
      rig.activities().nextResult();

      assertEquals("e-1", rig.activities().nextProjection().cause());
      assertEquals(new Rejection(WORKSPACE, "r-1", "r-1." + ta.activation(),
          Decisions.STEP_ALREADY_RESOLVED, null, "e-2", CORRELATION),
          rig.activities().nextRejection());
    }
  }

  /**
   * Dois ramos: a tarefa "t" e o subprocesso "sp" com a tarefa "h", preso à
   * exceção interruptiva "x", que leva ao Fim.
   */
  private static Graph personBesideASubprocessThatTheExceptionEnds() {
    return graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("t"), RunGraphs.subprocess("sp", around(task("h"))),
            RunGraphs.exception("x", "sp"), end("e1"), end("e2"), end("e3")),
        List.of(link("s", "p"), link("p", "a", "t"), link("p", "b", "sp"),
            link("t", "e1"), link("sp", "e2"), link("x", "e3")));
  }

  /**
   * NOTE: o histórico deste cenário gravado antes da correção é o
   * {@code decision-left-queued}, e o gravado com ela, o
   * {@code decision-rejections}, ambos do {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void aDecisionOnItsWayWhenTheRunEndsIsRejectedAsClosed() {
    try (WorkflowRig rig = WorkflowRig
        .of(personBesideASubprocessThatTheExceptionEnds())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      List<Projection> first = List.of(rig.activities().nextProjection());
      StepOpened t = openedIn(first, "t");
      StepOpened h = openedIn(first, "sp/h");
      rig.activities().holdProjections();
      workflow.decide(complete("e-t", t.activation(), "t"));
      rig.activities().awaitProjectionHeld();

      workflow.decide(new DecisionInput("e-x", "r-1.sp", null, "sp",
          DecisionInput.RAISE, List.of(), Map.of(), null, "x"));
      workflow.decide(complete("e-h", h.activation(), "sp/h"));
      rig.activities().releaseProjections();
      RunView done = rig.stub("r-1").getResult(RunView.class);
      rig.recordHistory("r-1", "decision-rejections");
      Rejection rejected = rig.activities().nextRejection();

      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(new Rejection(WORKSPACE, "r-1", "r-1." + h.activation(),
          Decisions.RUN_CLOSED, null, "e-h", CORRELATION), rejected);
    }
  }

  @Test
  void aDecisionOnItsWayWhenTheRunIsCancelledIsRejectedAsClosed() {
    try (WorkflowRig rig = WorkflowRig
        .of(personBesideASubprocessThatTheExceptionEnds())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      List<Projection> first = List.of(rig.activities().nextProjection());
      StepOpened t = openedIn(first, "t");
      StepOpened h = openedIn(first, "sp/h");
      rig.activities().holdProjections();
      workflow.decide(complete("e-t", t.activation(), "t"));
      rig.activities().awaitProjectionHeld();
      workflow.decide(complete("e-h", h.activation(), "sp/h"));

      rig.stub("r-1").cancel();
      EngineResult cancelled = rig.activities().nextResult();
      Rejection rejected = rig.activities().nextRejection();
      rig.activities().releaseProjections();

      assertEquals(EngineResult.CANCELLED, cancelled.closingCause());
      assertEquals(new Rejection(WORKSPACE, "r-1", "r-1." + h.activation(),
          Decisions.RUN_CLOSED, null, "e-h", CORRELATION), rejected);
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
            WorkflowRig.document(around(task("it"))))),
        null);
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
            new VersionDocuments("{", List.of(), null));
        WorkflowRig startless = WorkflowRig
            .of(graph(List.of(task("t")), List.of()))) {
      missing.start("r-1", List.of());
      broken.start("r-2", List.of());
      startless.start("r-3", List.of());

      EngineResult gone = missing.activities().nextResult();
      assertEquals(EngineResult.CLOSED, gone.state());
      assertEquals(EngineResult.FAILED, gone.closingCause());
      assertEquals(RunDocuments.VERSION_MISSING, gone.reason());
      assertEquals("r-1/failed", gone.key());
      assertEquals("O documento da versão não é JSON.",
          broken.activities().nextResult().reason());
      assertEquals("O processo não tem um bloco Início.",
          startless.activities().nextResult().reason());
      RunView failed = missing.stub("r-1").getResult(RunView.class);
      assertEquals(RunView.FAILED, failed.status());
      assertEquals(RunDocuments.VERSION_MISSING, failed.reason());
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

  @Test
  void dispatchesTheTaskToTheRoleOfTheStepWithTheDueDateFromTheOpening() {
    Node human = node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.ASSIGNEE, new Assignee("role", "role-buyers"))
        .with(NodeField.DUE_IN, RunGraphs.hours(8));
    try (WorkflowRig rig = WorkflowRig.of(around(human))) {
      Instant before = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());
      rig.start("r-1", List.of(), "p-card");
      StepOpened opened = firstOpened(rig.activities().nextProjection());
      Instant after = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());

      assertEquals(new EffectView.AssigneeView("role", "role-buyers"),
          opened.assignee());
      Instant due = Instant.parse(opened.dueAt());
      Duration eight = Duration.ofHours(8);
      assertFalse(due.isBefore(before.plus(eight)));
      assertFalse(due.isAfter(after.plus(eight)));
    }
  }

  @Test
  void dispatchesTheTaskOfTheCardAssigneeToThePersonOfTheCard() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee("card-assignee", null));
    try (WorkflowRig rig = WorkflowRig.of(around(human))) {
      rig.start("r-1", List.of(), "p-card");

      StepOpened opened = firstOpened(rig.activities().nextProjection());

      assertEquals(new EffectView.AssigneeView("person", "p-card"),
          opened.assignee());
      assertNull(opened.dueAt());
    }
  }

  @Test
  void leavesTheTaskOfTheCardAssigneeToAnyMemberWhenTheCardHasNone() {
    Node approval = node("h", NodeKind.APPROVAL).with(NodeField.ASSIGNEE,
        new Assignee("card-assignee", null));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), approval, end("e")),
        List.of(link("s", "h"), link("h", "approved", "e"),
            link("h", "rejected", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      rig.start("r-1", List.of());

      StepOpened opened = firstOpened(rig.activities().nextProjection());

      assertNull(opened.assignee());
    }
  }

  @Test
  void dispatchesTheTaskOfAPersonToThatPerson() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee("person", "p-ana"));
    try (WorkflowRig rig = WorkflowRig.of(around(human))) {
      rig.start("r-1", List.of(), "p-card");

      StepOpened opened = firstOpened(rig.activities().nextProjection());

      assertEquals(new EffectView.AssigneeView("person", "p-ana"),
          opened.assignee());
    }
  }

  /** O Início, o temporizador de 1 hora, a etapa seguinte e o Fim. */
  private static Graph timerFlow() {
    Node timer = node("tm", NodeKind.TIMER).with(NodeField.DURATION,
        RunGraphs.hours(1));
    return graph(List.of(node("s", NodeKind.START), timer, task("after"),
        end("e")),
        List.of(link("s", "tm"), link("tm", "after"), link("after", "e")));
  }

  /** Os instantes do disparo da primeira decisão da projeção. */
  private static EffectView.FiringView firingIn(Projection projection) {
    return assertInstanceOf(DecisionTaken.class, projection.effects().get(0))
        .firing();
  }

  private static Node timerUntil(String id, String until) {
    return node(id, NodeKind.TIMER).with(NodeField.TIMER_MODE, "until")
        .with(NodeField.UNTIL, until);
  }

  /**
   * NOTE: o histórico deste cenário é o {@code real-timers} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theTimerOfTheCurrentSemanticsWaitsForTheClockWithoutATask() {
    try (WorkflowRig rig = WorkflowRig.of(timerFlow(), Semantics.CURRENT)) {
      Instant before = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());
      RunWorkflow workflow = rig.start("r-timer", List.of());
      Projection first = rig.activities().nextProjection();
      Instant after = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());

      EffectView.TimerStarted timer = assertInstanceOf(
          EffectView.TimerStarted.class, first.effects().get(0));
      assertEquals(1, first.effects().size());
      assertEquals("tm", timer.step());
      assertEquals("tm", timer.stepName());
      Instant due = Instant.parse(timer.dueAt());
      assertFalse(due.isBefore(before.plus(Duration.ofHours(1))));
      assertFalse(due.isAfter(after.plus(Duration.ofHours(1))));

      rig.environment().sleep(Duration.ofHours(2));
      Projection elapsed = rig.activities().nextProjection();

      assertEquals("r-timer/expired-" + timer.activation(), elapsed.cause());
      EffectView.FiringView firing = firingIn(elapsed);
      assertEquals(new DecisionTaken(timer.activation(), "tm", "tm",
          List.of(), firing), elapsed.effects().get(0));
      assertEquals(timer.dueAt(), firing.dueAt());
      assertEquals(due.minus(Duration.ofHours(1)),
          Instant.parse(firing.armedAt()));
      assertFalse(Instant.parse(firing.firedAt()).isBefore(due));
      StepOpened next = assertInstanceOf(StepOpened.class,
          elapsed.effects().get(1));
      assertEquals("after", next.step());
      workflow.decide(complete("e-1", next.activation(), "after"));
      RunView done = rig.stub("r-timer").getResult(RunView.class);
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory("r-timer", "real-timers");
    }
  }

  @Test
  void aTimerUntilADateElapsesAtTheInstantOfItsOffsetOrInUtc() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            timerUntil("a", "2026-01-05T10:00-03:00"),
            timerUntil("b", "2026-01-05T10:00"), end("e")),
        List.of(link("s", "a"), link("a", "b"), link("b", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      rig.start("r-1", List.of());

      EffectView.TimerStarted first = assertInstanceOf(
          EffectView.TimerStarted.class,
          rig.activities().nextProjection().effects().get(0));
      Projection afterFirst = rig.activities().nextProjection();

      assertEquals("2026-01-05T13:00:00Z", first.dueAt());
      assertEquals(new DecisionTaken(first.activation(), "a", "a", List.of(),
          firingIn(afterFirst)), afterFirst.effects().get(0));
      assertEquals("2026-01-05T10:00:00Z", assertInstanceOf(
          EffectView.TimerStarted.class, afterFirst.effects().get(1))
          .dueAt());
    }
  }

  @Test
  void aTimerInsideASubprocessThatIsInterruptedIsWithdrawn() {
    Graph inner = graph(List.of(node("is", NodeKind.START),
        node("tm", NodeKind.TIMER).with(NodeField.DURATION,
            RunGraphs.hours(1)),
        end("ie")), List.of(link("is", "tm"), link("tm", "ie")));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.subprocess("sp", inner),
            RunGraphs.exception("x", "sp"), task("after"), end("e")),
        List.of(link("s", "sp"), link("sp", "e"), link("x", "after"),
            link("after", "e")));
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      EffectView.TimerStarted inside = assertInstanceOf(
          EffectView.TimerStarted.class,
          rig.activities().nextProjection().effects().get(0));

      workflow.decide(new DecisionInput("e-1", "r-1.sp", null, "sp",
          DecisionInput.RAISE, List.of(), Map.of(), null, "x"));
      Projection next = rig.activities().nextProjection();

      assertEquals("sp/tm", inside.step());
      assertEquals(new EffectView.StepWithdrawn(inside.activation(), "sp/tm",
          "tm", InterpreterWorkflow.INTERRUPTED), next.effects().get(0));
      assertEquals("after", assertInstanceOf(StepOpened.class,
          next.effects().get(1)).step());
    }
  }

  @Test
  void theTimerOfTheFirstSemanticsStillOpensATaskForAPerson() {
    try (WorkflowRig rig = WorkflowRig.of(timerFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened timer = firstOpened(rig.activities().nextProjection());

      assertEquals("tm", timer.step());
      assertEquals("timer", timer.form().kind());
      assertNull(timer.dueAt());
      workflow.decide(complete("e-1", timer.activation(), "tm"));
      Projection next = rig.activities().nextProjection();
      assertEquals(new DecisionTaken(timer.activation(), "tm", "tm",
          List.of()), next.effects().get(0));
      assertEquals("after", assertInstanceOf(StepOpened.class,
          next.effects().get(1)).step());
    }
  }

  /**
   * Tarefa humana {@code h} com prazo de 1 h: a saída leva a {@code done} e o
   * prazo expirado a {@code late}, as duas tarefas antes do Fim.
   */
  private static Graph expiringFlow() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        RunGraphs.hours(1));
    return graph(
        List.of(node("s", NodeKind.START), human, task("done"), task("late"),
            end("e")),
        List.of(link("s", "h"), link("h", "done"), link("h", "expired", "late"),
            link("done", "e"), link("late", "e")));
  }

  @Test
  void theDueDateExpiresTheStepThatFollowsTheExpiredPath() {
    try (WorkflowRig rig = WorkflowRig.of(expiringFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      rig.environment().sleep(Duration.ofHours(2));
      Projection expired = rig.activities().nextProjection();

      assertEquals("r-1/expired-" + opened.activation(), expired.cause());
      assertEquals(new EffectView.StepWithdrawn(opened.activation(), "h", "h",
          InterpreterWorkflow.EXPIRED), expired.effects().get(0));
      assertEquals("late", assertInstanceOf(StepOpened.class,
          expired.effects().get(1)).step());
      assertEquals(Decisions.STEP_ALREADY_RESOLVED, refusalOf(
          () -> workflow.decide(complete("e-1", opened.activation(), "h"))));
    }
  }

  @Test
  void aStepDecidedBeforeItsDueDateDoesNotExpire() {
    try (WorkflowRig rig = WorkflowRig.of(expiringFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());
      workflow.decide(complete("e-1", opened.activation(), "h"));
      StepOpened done = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(1));

      rig.environment().sleep(Duration.ofHours(2));
      workflow.decide(complete("e-2", done.activation(), "done"));
      Projection next = rig.activities().nextProjection();

      assertEquals("e-2", next.cause());
      assertEquals(new DecisionTaken(done.activation(), "done", "done",
          List.of()), next.effects().get(0));
    }
  }

  /** No histórico gravado antes do {@code pause-gates}. */
  @Test
  void theDueDateRunsDuringThePauseAndTheStepExpiresOnResume() {
    try (WorkflowRig rig = WorkflowRig.beforePauseGates(expiringFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());
      workflow.pause();
      rig.activities().nextResult();

      rig.environment().sleep(Duration.ofHours(2));
      List<String> whilePaused = workflow.view().openSteps();
      workflow.resume();
      rig.activities().nextResult();
      Projection expired = rig.activities().nextProjection();

      assertEquals(List.of("h"), whilePaused);
      assertEquals(new EffectView.StepWithdrawn(opened.activation(), "h", "h",
          InterpreterWorkflow.EXPIRED), expired.effects().get(0));
    }
  }

  /** No histórico gravado antes do {@code pause-gates}. */
  @Test
  void aDecisionAlreadyAcceptedWinsOverTheDueDateThatPassedWithIt() {
    try (WorkflowRig rig = WorkflowRig.beforePauseGates(expiringFlow())) {
      RunWorkflow workflow = rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());
      workflow.pause();
      rig.activities().nextResult();
      rig.environment().sleep(Duration.ofHours(2));

      rig.activities().holdResults();
      workflow.resume();
      assertFalse(workflow.view().paused());
      workflow.decide(complete("e-1", opened.activation(), "h"));
      rig.activities().releaseResults();
      rig.activities().nextResult();
      Projection decided = rig.activities().nextProjection();

      assertEquals("e-1", decided.cause());
      assertEquals(new DecisionTaken(opened.activation(), "h", "h",
          List.of()), decided.effects().get(0));
      assertEquals("done", assertInstanceOf(StepOpened.class,
          decided.effects().get(1)).step());
    }
  }

  @Test
  void anExpiryThatEndsTheRunStillTellsTheTaskItExpired() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        RunGraphs.hours(1));
    Node late = node("x", NodeKind.END).with(NodeField.OUTCOME, "expired");
    Graph drawing = graph(List.of(node("s", NodeKind.START), human, end("e"),
        late),
        List.of(link("s", "h"), link("h", "e"),
            link("h", "expired", "x")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      rig.start("r-1", List.of());
      StepOpened opened = firstOpened(rig.activities().nextProjection());

      rig.environment().sleep(Duration.ofHours(2));
      Projection expired = rig.activities().nextProjection();

      assertEquals(new EffectView.StepWithdrawn(opened.activation(), "h", "h",
          InterpreterWorkflow.EXPIRED), expired.effects().get(0));
      assertEquals("expired", assertInstanceOf(EffectView.Finished.class,
          expired.effects().get(1)).outcomeKind());
    }
  }

  @Test
  void theStepThatIsDueFirstExpiresFirst() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b", "c"),
            dueIn("ha", 2), dueIn("hb", 1), dueIn("hc", 3), task("late"),
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ha"), link("p", "b", "hb"),
            link("p", "c", "hc"), link("ha", "j"), link("hb", "j"),
            link("hc", "j"), link("j", "e"), link("hb", "expired", "late")));
    try (WorkflowRig rig = WorkflowRig.of(drawing)) {
      rig.start("r-1", List.of());
      rig.activities().nextProjection();

      rig.environment().sleep(Duration.ofMinutes(90));
      Projection expired = rig.activities().nextProjection();

      EffectView.StepWithdrawn withdrawn = assertInstanceOf(
          EffectView.StepWithdrawn.class, expired.effects().get(0));
      assertEquals("hb", withdrawn.step());
      assertEquals(InterpreterWorkflow.EXPIRED, withdrawn.reason());
    }
  }

  private static Node dueIn(String id, int hours) {
    return node(id, NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        RunGraphs.hours(hours));
  }

  @Test
  void aStepLeftByTheDueDateOfItsOwnIsExpiredAndTheOthersKeepTheirReason() {
    RunOpenStep step = new RunOpenStep("token-1", "h", NodeKind.HUMAN_TASK,
        "h", List.of(), RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.COMPLETE, List.of(), false, List.of(), List.of(),
        Map.of(), null, RunOpenStep.Times.NONE);
    RunEffect byDeadline = new RunEffect.StepResolved("h", "h",
        RunEffect.ResolvedBy.DEADLINE, List.of(), List.of(), null);
    RunEffect byPerson = new RunEffect.StepResolved("h", "h",
        RunEffect.ResolvedBy.PERSON, List.of(), List.of(), null);
    RunEffect elsewhere = new RunEffect.StepResolved("other", "o",
        RunEffect.ResolvedBy.DEADLINE, List.of(), List.of(), null);

    assertEquals(InterpreterWorkflow.EXPIRED,
        InterpreterWorkflow.withdrawalOf(step, List.of(byDeadline)));
    assertEquals(InterpreterWorkflow.PATH_ENDED,
        InterpreterWorkflow.withdrawalOf(step, List.of(byPerson, elsewhere)));
  }
}
