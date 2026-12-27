package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.due;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.PARALLEL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.SEQUENTIAL;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.atMost;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perCandidate;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.perItem;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.repeated;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.times;
import static dev.processplatform.process.graph.domain.model.RepetitionGraphs.until;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;

/**
 * O que acontece com cada instância da tarefa humana e da aprovação que se
 * repetem, e com o conjunto delas.
 */
class InterpreterRepetitionTest {

  private static final String STEP = "ht";
  private static final String AFTER = "after";
  private static final String NOTE = "nota";
  private static final String THREE = "3";
  private static final String CONDITION = "condicao";

  private static Node form() {
    return withFields(node(STEP, NodeKind.HUMAN_TASK),
        field(NOTE, "text").withKey(NOTE));
  }

  private static ScriptedExpressions rules() {
    return new ScriptedExpressions().returning(THREE, 3.0);
  }

  private static RunDriver started(Node step, ScriptedExpressions rules) {
    return RunDriver.started(graph(
        List.of(node("s", NodeKind.START), step, task(AFTER)),
        List.of(link("s", STEP), link(STEP, AFTER))), rules);
  }

  private static RunDriver threeTimes(String mode) {
    return started(repeated(form(), times(mode, THREE)), rules());
  }

  private static RunToken token(RunDriver run, int position) {
    return run.state().tokens().get(position);
  }

  private static RunEvent answer(RunDriver run, int position, String note) {
    return new RunEvent.Complete(STEP, token(run, position).id(),
        Map.of(NOTE, note), null);
  }

  private static RunEvent skip(RunDriver run, int position) {
    return new RunEvent.Skip(STEP, token(run, position).id(), List.of(),
        "sem resposta");
  }

  private static RunEffect.RepetitionEnded ended(RunDriver run) {
    return run.effect(RunEffect.RepetitionEnded.class);
  }

  private static List<RunOpenStep> open(RunDriver run,
      ScriptedExpressions rules) {
    return RunOpenSteps.of(run.plan(), run.state(), rules);
  }

  @Test
  void theSkippedInstanceLeavesItsPositionEmptyAndCountsAsTerminated() {
    RunDriver run = threeTimes(PARALLEL);

    run.apply(skip(run, 1)).apply(answer(run, 0, "a"));
    run.apply(answer(run, 0, "c"));

    assertEquals(List.of(AFTER), run.refs());
    assertEquals(Arrays.asList("a", null, "c"),
        run.values(STEP).get(NOTE));
    assertEquals(new RunEffect.RepetitionEnded(STEP, STEP,
        StepRepetition.Mode.PARALLEL, 3, 2, 1, RepetitionEnding.ALL_INSTANCES,
        List.of()), ended(run));
  }

  @Test
  void theSkippedInstanceHasNoExitToChoose() {
    RunDriver run = threeTimes(PARALLEL);

    assertEquals(RunRefusal.NOTHING_TO_CHOOSE, run.refuse(
        new RunEvent.Skip(STEP, token(run, 0).id(), List.of("out"), null)));
  }

  @Test
  void theOverdueInstanceIsTerminatedAndTheNextOneOpens() {
    Node step = repeated(form().with(NodeField.DUE_IN, hours(2)),
        times(SEQUENTIAL, THREE));
    RunDriver run = started(step, rules());

    run.apply(new RunEvent.DeadlineReached(STEP, token(run, 0).id(), null));

    assertEquals(RunEffect.ResolvedBy.DEADLINE,
        run.effect(RunEffect.StepResolved.class).by());
    assertEquals(2, open(run, rules()).get(0).repetition().loopCounter());
  }

  @Test
  void theReopenedInstanceKeepsItsPosition() {
    RunDriver run = threeTimes(PARALLEL);
    String before = token(run, 1).id();

    run.apply(new RunEvent.Reopen(STEP, before));

    RunEffect.StepOpened opened = assertInstanceOf(RunEffect.StepOpened.class,
        run.effects().get(0));
    assertEquals("token-4", opened.token());
    assertEquals(List.of(1, 3, 2), open(run, rules()).stream()
        .map(step -> step.repetition().loopCounter()).toList());
    assertEquals(3, run.state().collections().get(STEP).openItems().size());
  }

  @Test
  void theInterruptingExceptionRaisedInOneInstanceTakesTheWholeSet() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            repeated(form(), times(PARALLEL, THREE)), exception("x", STEP),
            task(AFTER), task("out")),
        List.of(link("s", STEP), link(STEP, AFTER), link("x", "out")));
    RunDriver run = RunDriver.started(drawing, rules());

    run.apply(answer(run, 0, "a"));
    run.apply(new RunEvent.Raise(STEP, token(run, 0).id(), "x", null));

    assertEquals(List.of("out"), run.refs());
    assertEquals(new RunEffect.RepetitionEnded(STEP, STEP,
        StepRepetition.Mode.PARALLEL, 3, 1, 2, RepetitionEnding.INTERRUPTED,
        List.of("token-2", "token-3")), ended(run));
    assertEquals(Map.of(), run.state().collections());
  }

  @Test
  void theExceptionThatDoesNotInterruptKeepsTheInstances() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            repeated(form(), times(PARALLEL, THREE)),
            exception("x", STEP).with(NodeField.INTERRUPTING, false),
            task(AFTER), task("out")),
        List.of(link("s", STEP), link(STEP, AFTER), link("x", "out")));
    RunDriver run = RunDriver.started(drawing, rules());

    run.apply(new RunEvent.Raise(STEP, token(run, 0).id(), "x", null));

    assertEquals(List.of(STEP, STEP, STEP, "out"), run.refs());
  }

  @Test
  void theClockOfTheRepeatedTaskPassesToTheNextInstance() {
    RunDriver run = RunDriver.started(
        guarded(repeated(form(), times(SEQUENTIAL, THREE)),
            after("b", STEP, "PT30M")),
        rules());
    String first = token(run, 0).id();

    run.apply(answer(run, 0, "a"));

    assertEquals(
        new RunEffect.BoundaryTimerCarried(STEP, token(run, 0).id(), "b",
            first),
        run.effect(RunEffect.BoundaryTimerCarried.class));
    assertEquals(1, run.state().boundaryTimers().size());
  }

  @Test
  void theClockThatInterruptsTakesEveryInstance() {
    RunDriver run = RunDriver.started(
        guarded(repeated(form(), times(PARALLEL, THREE)),
            after("b", STEP, "PT30M")),
        rules());
    run.apply(answer(run, 0, "a"));

    run.apply(due(STEP, "b"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(2,
        run.effect(RunEffect.BoundaryTriggered.class).cancelledItems());
    assertEquals(new RunEffect.RepetitionEnded(STEP, STEP,
        StepRepetition.Mode.PARALLEL, 3, 1, 2, RepetitionEnding.INTERRUPTED,
        List.of("token-2", "token-3")), ended(run));
  }

  @Test
  void theClockThatDoesNotInterruptFiresOnceForTheWholeSet() {
    RunDriver run = RunDriver.started(
        guarded(repeated(form(), times(PARALLEL, THREE)),
            nonInterrupting(after("b", STEP, "PT30M"))),
        rules());

    run.apply(due(STEP, "b"));

    assertEquals(List.of(STEP, STEP, STEP, "r-b"), run.refs());
    assertEquals(List.of(), run.state().boundaryTimers());
  }

  @Test
  void theErrorEndOfTheProcessEndsTheRepetitionThatWasRunning() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"),
            repeated(form(), times(PARALLEL, THREE)), task("t"),
            ErrorGraphs.throwing("x", "estoque")),
        List.of(link("s", "p"), link("p", "a", STEP), link("p", "b", "t"),
            link("t", "x")))
        .withDeclarations(ErrorGraphs.declarations());
    RunDriver run = RunDriver.started(drawing, rules());

    run.apply(complete("t"));

    assertEquals(RepetitionEnding.PATH_ENDED, ended(run).ending());
    assertEquals(3, ended(run).terminated());
  }

  @Test
  void theConditionThatFailsCountsAsFalseAndIsToldOnce() {
    RunDriver run = started(
        repeated(form(), until(times(PARALLEL, THREE), CONDITION)),
        rules().failing(CONDITION, "O dado não existe."));

    run.apply(answer(run, 0, "a"));
    assertEquals(new RunEffect.RepetitionProblem(STEP, STEP, CONDITION,
        "O dado não existe."), run.effect(RunEffect.RepetitionProblem.class));

    run.apply(answer(run, 0, "b"));
    assertEquals(0, run.effects().stream()
        .filter(RunEffect.RepetitionProblem.class::isInstance).count());
    assertEquals(List.of(STEP), run.refs());
  }

  @Test
  void theConditionReadsTheCountsAfterTheAnswerAndSkipsTheTerminated() {
    List<Map<String, Object>> seen = new ArrayList<>();
    ScriptedExpressions rules = rules().computing(CONDITION, scope -> {
      seen.add(scope.repetition());
      return new Evaluated(false);
    });
    RunDriver run = started(
        repeated(form(), until(times(PARALLEL, THREE), CONDITION)), rules);

    run.apply(skip(run, 0)).apply(answer(run, 0, "b"));

    assertEquals(List.of(Map.of("numero", 2.0, "total", 3.0, "criadas", 3.0,
        "ativas", 1.0, "concluidas", 1.0, "terminadas", 1.0)), seen);
  }

  @Test
  void inSequenceTheCreatedOnesAreTheActivePlusCompletedPlusTerminated() {
    List<Map<String, Object>> seen = new ArrayList<>();
    ScriptedExpressions rules = rules().computing(CONDITION, scope -> {
      seen.add(scope.repetition());
      return new Evaluated(false);
    });
    RunDriver run = started(
        repeated(form(), until(times(SEQUENTIAL, THREE), CONDITION)), rules);

    run.apply(skip(run, 0)).apply(answer(run, 0, "b"));

    assertEquals(List.of(Map.of("numero", 2.0, "total", 3.0, "criadas", 2.0,
        "ativas", 0.0, "concluidas", 1.0, "terminadas", 1.0)), seen);
  }

  @Test
  void theAnswersStayHiddenFromTheOtherStepsUntilTheSetEnds() {
    RunDriver run = threeTimes(PARALLEL);

    run.apply(answer(run, 0, "a"));

    assertNull(run.state().data().get(STEP));
  }

  @Test
  void theInstanceReadsItsOwnItemInTheInitialValue() {
    Map<String, Object> row = Map.of("nome", "Alfa", "valor", 10.0);
    ScriptedExpressions rules = new ScriptedExpressions()
        .returning("itens", List.of(row, "b"))
        .computing("nome", scope -> new Evaluated(
            String.valueOf(scope.repetition().get("item"))));
    Node step = repeated(
        withFields(node(STEP, NodeKind.HUMAN_TASK),
            field(NOTE, "text").withInitial("nome")),
        perItem(PARALLEL, "itens"));

    List<RunOpenStep> open = open(started(step, rules), rules);

    assertEquals(new StepInstance(StepRepetition.Mode.PARALLEL, 1, 2, row),
        open.get(0).repetition());
    assertNull(open.get(0).item());
    assertEquals(Map.of(NOTE, "b"), open.get(1).initialValues());
  }

  @Test
  void theStoppedStepOnlyStartsOver() {
    List<Object> results = new ArrayList<>(List.of(101.0, 2.0));
    ScriptedExpressions rules = new ScriptedExpressions().computing(THREE,
        scope -> new Evaluated(results.remove(0)));
    RunDriver run = started(repeated(form(), times(PARALLEL, THREE)), rules);
    String stopped = token(run, 0).id();

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(
        new RunEvent.Complete(STEP, stopped, Map.of(), null)));
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(
        new RunEvent.Skip(STEP, stopped, List.of(), null)));

    run.apply(new RunEvent.Reopen(STEP, stopped));

    assertEquals(List.of(STEP, STEP), run.refs());
    assertEquals(2, run.effect(RunEffect.RepetitionStarted.class)
        .instances());
  }

  @Test
  void theOriginThatDoesNotServeStopsTheStepWithTheReason() {
    assertEquals(RunInstances.NOT_A_LIST,
        problemOf(perItem(PARALLEL, "x"), "texto"));
    assertEquals(RunInstances.NOT_A_LIST,
        problemOf(perItem(PARALLEL, "x"), List.of(true)));
    assertEquals(RunInstances.NOT_A_LIST,
        problemOf(perItem(PARALLEL, "x"), Arrays.asList("a", null)));
    assertEquals(RunInstances.NOT_A_LIST,
        problemOf(perItem(PARALLEL, "x"),
            List.of(Map.of("a", List.of("b")))));
    assertEquals(RunInstances.TOO_MANY,
        problemOf(perItem(PARALLEL, "x"), Collections.nCopies(101, "a")));
    assertEquals(RunInstances.NO_CANDIDATES,
        problemOf(perCandidate(PARALLEL), "nada"));
    assertEquals(RunInstances.INCOMPLETE,
        problemOf(times("random", "x"), 3.0));
  }

  private static String problemOf(Repetition repetition, Object value) {
    RunDriver run = started(repeated(form(), repetition),
        new ScriptedExpressions().returning("x", value));
    return run.effect(RunEffect.RepetitionStopped.class).message();
  }

  @Test
  void theOriginThatIsNotComputedStopsTheStepWithItsReason() {
    RunDriver run = started(repeated(form(), perItem(PARALLEL, "x")),
        new ScriptedExpressions().failing("x", "O dado x não existe."));

    assertEquals(new RunEffect.RepetitionStopped(STEP, STEP, "token-1",
        StepRepetition.Origin.LIST, "O dado x não existe."),
        run.effect(RunEffect.RepetitionStopped.class));
  }

  @Test
  void theLimitHoldsTheOthersUntilOneEnds() {
    RunDriver run = started(
        repeated(form(), atMost(times(PARALLEL, THREE), 2)), rules());
    assertEquals(List.of(STEP, STEP), run.refs());

    run.apply(answer(run, 0, "a"));

    assertEquals(List.of(2, 3), open(run, rules()).stream()
        .map(step -> step.repetition().loopCounter()).toList());
  }

  @Test
  void theRejectedInstanceStillNeedsTheReason() {
    RunDriver run = started(repeated(node(STEP, NodeKind.APPROVAL),
        times(PARALLEL, THREE)), rules());
    String token = token(run, 0).id();

    assertEquals(RunRefusal.NOTE_REQUIRED, run.refuse(new RunEvent.Choose(
        STEP, token, List.of("rejected"), Map.of(), null)));

    run.apply(new RunEvent.Choose(STEP, token, List.of("rejected"), Map.of(),
        "caro"));
    assertEquals(
        List.of(new RunEffect.ExitTaken("rejected", "Rejeitado", null)),
        run.effect(RunEffect.StepResolved.class).exits());
    assertEquals(2, run.refs().size());
  }

  @Test
  void theSemanticsBeforeTheFourthOpensTheStepOnce() {
    RunLevel plan = RunLevel.of(
        around(repeated(form(), times(PARALLEL, THREE))),
        PublishedGraphs.none(), new Semantics(3));

    RunDriver run = RunDriver.started(plan, rules());

    assertEquals(List.of(STEP), run.refs());
    assertEquals(Map.of(), run.state().collections());
    assertNull(open(run, rules()).get(0).repetition());
  }

  @Test
  void theMigratedRunDoesNotResumeInTheStepThatRepeats() {
    RunLevel plan = RunGraphs
        .plan(around(repeated(form(), times(PARALLEL, THREE))));
    ResumeEntry entry = new ResumeEntry(STEP, "token-1", 2, List.of(),
        Map.of(), Map.of(), null, null, null, Map.of(), List.of(), null);

    InterpreterResult result = new Interpreter(rules()).resume(plan, entry);

    assertEquals(new InterpreterResult.Refused(RunRefusal.RESUME_REPETITION),
        result);
  }

  @Test
  void theMigrationChecksEachAnswerOfTheListsItCarries() {
    RunLevel plan = RunGraphs
        .plan(around(repeated(form(), times(PARALLEL, THREE))));
    RunStep step = plan.step(STEP).orElseThrow();
    RunStepData data = RunStepData.of(
        Map.of(NOTE, Arrays.asList("a", null), "parecer",
            Arrays.asList(null, "b")),
        null, null);

    assertEquals(List.of(), RunMigrationData.check(plan,
        Map.of(STEP, new RunMigrationData.Carried(step, data)), rules()));
  }

  @Test
  void theSubjectOfTheTaskReadsTheInstance() {
    Node step = repeated(form().with(NodeField.SUBJECT, "assunto"),
        times(PARALLEL, THREE));
    ScriptedExpressions rules = rules().computing("assunto",
        scope -> new Evaluated("Cotação " + scope.repetition().get("numero")));
    RunDriver run = started(step, rules);

    TaskBrief brief = TaskBriefs
        .of(run.plan(), run.state(), token(run, 1), rules).orElseThrow();

    assertEquals("Cotação 2.0", brief.presentation().subject());
  }
}
