package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.ErrorGraphs.CREDIT_CODE;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.STOCK_CODE;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.catching;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.failingSubprocess;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.ErrorGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class InterpreterErrorsTest {

  private static final String STOCK_NAME = "SemEstoque";

  private static final Semantics BEFORE_ERRORS = new Semantics(3);

  /** O processo que termina no erro depois da tarefa "t". */
  private static Graph failingProcess(Node errorEnd) {
    return graph(List.of(node("s", NodeKind.START), task("t"), errorEnd),
        List.of(link("s", "t"), link("t", errorEnd.id())))
        .withDeclarations(ErrorGraphs.declarations());
  }

  private static RunDriver failedProcess() {
    Node errorEnd = throwing("x", "estoque").with(NodeField.OUTCOME,
        "rejected");
    return RunDriver.started(failingProcess(errorEnd)).apply(complete("t"));
  }

  private static List<RunOpenStep> openSteps(RunDriver run) {
    return RunOpenSteps.of(run.plan(), run.state(),
        new ScriptedExpressions());
  }

  private static boolean has(RunDriver run,
      Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  private static RunEvent failure(String step, Map<String, Object> values) {
    return new RunEvent.ActivityFailed(step, null, STOCK_CODE, values);
  }

  @Test
  void theErrorTerminatesTheSubprocessAndFollowsTheCatchingBoundary() {
    RunDriver run = RunDriver.started(
        guarded(failingSubprocess(), catching("b", "sp", "estoque")));
    assertEquals(List.of("sp", "sp/t1", "sp/t2"), run.refs());

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-b"), run.refs());
    RunEffect.ErrorThrown thrown = run.effect(RunEffect.ErrorThrown.class);
    assertEquals("sp/x", thrown.step());
    assertEquals(STOCK_CODE, thrown.errorCode());
    assertEquals(STOCK_NAME, thrown.errorName());
    assertEquals(RunEffect.ErrorOrigin.EVENT, thrown.origin());
    RunEffect.ErrorCaught caught = run.effect(RunEffect.ErrorCaught.class);
    assertEquals("sp", caught.step());
    assertEquals("b", caught.exception());
    assertEquals(STOCK_CODE, caught.errorCode());
  }

  @Test
  void theBoundaryOfTheErrorCodeWinsOverTheOneThatCatchesAny() {
    RunDriver run = RunDriver.started(guarded(failingSubprocess(),
        exception("g", "sp"), catching("b", "sp", "estoque")));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theBoundaryWithoutDefinitionCatchesAnyError() {
    RunDriver run = RunDriver
        .started(guarded(failingSubprocess(), exception("g", "sp")));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-g"), run.refs());
  }

  @Test
  void aDefinitionWithoutErrorCatchesAnyError() {
    RunDriver run = RunDriver
        .started(guarded(failingSubprocess(), catching("b", "sp", null)));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theErrorNotCaughtInsideGoesUpToTheOuterSubprocess() {
    Graph deepest = graph(
        List.of(node("ds", NodeKind.START), throwing("x", "estoque")),
        List.of(link("ds", "x")));
    Graph inner = graph(
        List.of(node("is", NodeKind.START), subprocess("sp2", deepest),
            end("y"), catching("c", "sp2", "credito"), task("rc")),
        List.of(link("is", "sp2"), link("sp2", "y"), link("c", "rc"),
            link("rc", "y")));

    RunDriver run = RunDriver.started(guarded(subprocess("sp", inner),
        catching("b", "sp", "estoque")));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals("sp", run.effect(RunEffect.ErrorCaught.class).step());
  }

  @Test
  void anErrorOfTheProcessWithoutCatchLeavesTheStepFailed() {
    RunDriver run = failedProcess();

    assertEquals(RunState.Status.RUNNING, run.state().status());
    assertEquals(List.of("x"), run.refs());
    RunToken token = run.state().tokens().get(0);
    assertEquals(RunToken.State.FAILED, token.state());
    RunEffect.ErrorUnresolved unresolved = run
        .effect(RunEffect.ErrorUnresolved.class);
    assertEquals(token.id(), unresolved.token());
    assertEquals(STOCK_CODE, unresolved.errorCode());
    assertEquals(RunEffect.ErrorOrigin.EVENT, unresolved.origin());
    RunOpenStep open = openSteps(run).get(0);
    assertEquals(RunToken.State.FAILED, open.state());
    assertNull(open.resolution());
    assertNull(open.waiting());
    assertEquals(List.of(), open.exceptions());
  }

  @Test
  void aPersonConfirmsTheErrorAndThePathEnds() {
    RunDriver run = failedProcess();

    run.apply(complete("x"));

    assertEquals(RunEffect.ResolvedBy.PERSON,
        run.effect(RunEffect.StepResolved.class).by());
    run.assertFinishedWith("Recusado");
  }

  @Test
  void theFailedStepRefusesTheOtherActions() {
    RunDriver run = failedProcess();

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(raise("x", "b")));
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(choose("x", "a")));
  }

  @Test
  void confirmingTheErrorOfASubprocessDoesNotFollowItsExit() {
    RunDriver run = RunDriver.started(guarded(failingSubprocess()));
    run.apply(complete("sp/t1"));
    assertEquals(List.of("sp", "sp/x"), run.refs());

    run.apply(complete("sp/x"));

    assertEquals(List.of(), run.refs());
    run.assertFinishedWith("Erro sem captura");
  }

  @Test
  void confirmingTheErrorClosesEverySubprocessLeftEmpty() {
    Graph deepest = graph(
        List.of(node("ds", NodeKind.START), throwing("x", "estoque")),
        List.of(link("ds", "x")));
    Graph inner = graph(
        List.of(node("is", NodeKind.START), subprocess("sp2", deepest),
            end("y")),
        List.of(link("is", "sp2"), link("sp2", "y")));
    RunDriver run = RunDriver.started(guarded(subprocess("sp", inner)));
    assertEquals(List.of("sp", "sp/sp2", "sp/sp2/x"), run.refs());

    run.apply(complete("sp/sp2/x"));

    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  @Test
  void theBoundaryOfAThrownErrorWasNotRaisedByHandBeforeTheClocks() {
    RunDriver run = BoundaryGraphs.startedWithoutClocks(
        guarded(failingSubprocess(), catching("b", "sp", "estoque")));

    assertEquals(RunRefusal.THROWN_ONLY, run.refuse(raise("sp", "b")));
    assertEquals(List.of(), openSteps(run).get(0).exceptions());
  }

  @Test
  void theBoundaryWithoutDefinitionIsStillRaisedByHand() {
    RunDriver run = RunDriver
        .started(guarded(failingSubprocess(), exception("g", "sp")));

    run.apply(raise("sp", "g"));

    assertEquals(List.of("r-g"), run.refs());
  }

  @Test
  void theFailureOfTheActivityIsCaughtAndItsDataIsRead() {
    Node activity = node("a", NodeKind.AUTOMATED_TASK);
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");
    Node recovery = withFields(task("r"), new StepField("m", "Motivo",
        StepField.TEXT, false, null, null, "etapas.falha.motivo"));
    Graph drawn = graph(
        List.of(node("s", NodeKind.START), activity, end("e"), boundary,
            recovery),
        List.of(link("s", "a"), link("a", "e"), link("b", "r"),
            link("r", "e")))
        .withDeclarations(ErrorGraphs.declarations());
    RunDriver run = RunDriver.started(drawn);

    run.apply(failure("a", Map.of("motivo", "sem saldo", "urgente", true,
        "extra", "fora", "valor", "dez")));

    assertEquals(List.of("r"), run.refs());
    assertEquals(Map.of("falha.motivo", "sem saldo", "falha.urgente", true),
        run.values("b"));
    assertEquals("payload-not-captured",
        run.effect(RunEffect.NodeProblem.class).code());
    assertEquals(RunEffect.ErrorOrigin.ACTIVITY,
        run.effect(RunEffect.ErrorThrown.class).origin());
    assertEquals(Map.of("m", "sem saldo"),
        openSteps(run).get(0).initialValues());
  }

  @Test
  void aNewCaptureReplacesTheDataKeptUnderTheSameKey() {
    Node boundary = capturing(catching("b", "a", "estoque"), "falha");
    Graph drawn = graph(
        List.of(node("s", NodeKind.START),
            node("a", NodeKind.AUTOMATED_TASK), end("e"), boundary, task("r")),
        List.of(link("s", "a"), link("a", "e"), link("b", "r"),
            link("r", "a")))
        .withDeclarations(ErrorGraphs.declarations());
    RunDriver run = RunDriver.started(drawn);
    run.apply(failure("a", Map.of("motivo", "primeiro", "urgente", true)));
    run.apply(complete("r"));

    run.apply(failure("a", Map.of("motivo", "segundo")));

    assertEquals(Map.of("falha.motivo", "segundo"), run.values("b"));
  }

  @Test
  void theFailureOfAnItemInterruptsTheWholeForEach() {
    Node each = node("fe", NodeKind.FOR_EACH).with(NodeField.SOURCE, "lista")
        .with(NodeField.MAX_CONCURRENCY, 2.0);
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("lista", List.of("um", "dois", "três"));
    RunDriver run = RunDriver.started(
        guarded(each, catching("b", "fe", "estoque")), expressions);
    assertEquals(List.of("fe", "fe"), run.refs());

    run.apply(failure("fe", Map.of()));

    assertEquals(List.of("r-b"), run.refs());
    assertTrue(run.state().collections().isEmpty());
  }

  @Test
  void aFailureWithoutCatchKeepsTheActivityOpen() {
    RunDriver run = RunDriver
        .started(guarded(node("a", NodeKind.AUTOMATED_TASK)));
    String token = run.state().tokens().get(0).id();

    run.apply(failure("a", Map.of()));

    assertEquals(List.of("a"), run.refs());
    assertEquals(RunToken.State.PENDING,
        run.state().tokens().get(0).state());
    RunEffect.ErrorUnresolved unresolved = run
        .effect(RunEffect.ErrorUnresolved.class);
    assertEquals(token, unresolved.token());
    assertEquals(RunEffect.ErrorOrigin.ACTIVITY, unresolved.origin());
  }

  @Test
  void refusesTheFailureOfATaskOfAPerson() {
    RunDriver run = RunDriver.started(guarded(task("t")));

    assertEquals(RunRefusal.NOT_AN_ACTIVITY,
        run.refuse(failure("t", Map.of())));
  }

  @Test
  void theThirdSemanticsKeepsTheErrorEndAsAnOrdinaryEnd() {
    Node errorEnd = throwing("x", "estoque").with(NodeField.OUTCOME,
        "rejected");
    RunDriver run = RunDriver.started(RunLevel.of(failingProcess(errorEnd),
        PublishedGraphs.none(), BEFORE_ERRORS));

    run.apply(complete("t"));

    assertFalse(has(run, RunEffect.ErrorThrown.class));
    run.assertFinishedWith("Recusado");
  }

  @Test
  void theThirdSemanticsHasNoActivityFailureAndRaisesTheBoundaryByHand() {
    Graph drawn = guarded(node("a", NodeKind.AUTOMATED_TASK),
        catching("b", "a", "estoque"));
    RunDriver run = RunDriver.started(
        RunLevel.of(drawn, PublishedGraphs.none(), BEFORE_ERRORS));

    assertEquals(RunRefusal.NOT_ACTIONABLE,
        run.refuse(failure("a", Map.of())));
    run.apply(raise("a", "b"));
    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theBoundaryCapturesTheDataTheErrorEndThrows() {
    Node filled = withFields(task("t1"), RunGraphs.field("motivo", "text"));
    Node errorEnd = throwing("x", "estoque").with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-x", TestActivities.mappings("motivo",
            "etapas.t1.campo_motivo", "valor", "dez", "urgente",
            "texto"))));
    Graph inner = graph(List.of(node("is", NodeKind.START), filled, errorEnd),
        List.of(link("is", "t1"), link("t1", "x")));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("dez", 10).returning("texto", "sim");
    RunDriver run = RunDriver.started(
        guarded(subprocess("sp", inner),
            capturing(catching("b", "sp", "estoque"), "falha")),
        expressions);

    run.apply(complete("sp/t1", Map.of("motivo", "sem saldo")));

    assertEquals(Map.of("falha.motivo", "sem saldo", "falha.valor", 10.0),
        run.values("b"));
    RunEffect.NodeProblem problem = run.effect(RunEffect.NodeProblem.class);
    assertEquals("payload-not-evaluated", problem.code());
    assertEquals("sp/x", problem.step());
  }

  @Test
  void anExpressionThatFailsLeavesItsFieldOutOfTheError() {
    Node errorEnd = throwing("x", "estoque").with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-x",
            TestActivities.mappings("motivo", "quebrada"))));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .failing("quebrada", "Divisão por zero.");
    RunDriver run = RunDriver.started(failingProcess(errorEnd), expressions);

    run.apply(complete("t"));

    assertTrue(run.effect(RunEffect.NodeProblem.class).message()
        .contains("Divisão por zero."));
    assertEquals(List.of("x"), run.refs());
  }

  @Test
  void anUncaughtErrorOfACalledRunEndsItAndGoesUp() {
    RunLevel plan = RunGraphs.plan(failingProcess(
        throwing("x", "estoque"))).asCalled();
    RunDriver run = RunDriver.started(plan);

    run.apply(complete("t"));

    assertEquals(STOCK_CODE,
        run.effect(RunEffect.ErrorPropagated.class).errorCode());
    run.assertFinishedWith(STOCK_NAME);
  }

  @Test
  void aFailureTheCallerCatchesByCodeEndsTheCalledRunAndGoesUp() {
    RunDriver run = calledActivity(
        new CaughtByCaller(false, List.of(STOCK_CODE)));

    run.apply(failure("a", Map.of("motivo", "sem saldo")));

    assertEquals(Map.of("motivo", "sem saldo"),
        run.effect(RunEffect.ErrorPropagated.class).values());
    run.assertFinishedWith(STOCK_CODE);
  }

  @Test
  void aCallerThatCatchesAnyErrorTakesTheFailureOfACalledRun() {
    RunDriver run = calledActivity(new CaughtByCaller(true, List.of()));

    run.apply(failure("a", Map.of()));

    assertEquals(STOCK_CODE,
        run.effect(RunEffect.ErrorPropagated.class).errorCode());
    run.assertFinishedWith(STOCK_CODE);
  }

  @Test
  void aFailureTheCallerDoesNotCatchStaysOnTheActivityOfTheCalledRun() {
    RunDriver run = calledActivity(
        new CaughtByCaller(false, List.of(CREDIT_CODE)));
    RunState before = run.state();

    run.apply(failure("a", Map.of()));

    assertEquals(before, run.state());
    assertEquals("a", run.effect(RunEffect.ErrorUnresolved.class).step());
  }

  @Test
  void aCalledRunWithoutCaughtCodesKeepsTheFailureOnTheActivity() {
    RunDriver run = RunDriver.started(RunGraphs
        .plan(guarded(node("a", NodeKind.AUTOMATED_TASK))).asCalled());
    RunState before = run.state();

    run.apply(failure("a", Map.of()));

    assertEquals(before, run.state());
    assertEquals(RunEffect.ErrorOrigin.ACTIVITY,
        run.effect(RunEffect.ErrorUnresolved.class).origin());
  }

  private static RunDriver calledActivity(CaughtByCaller caught) {
    return RunDriver.started(RunGraphs
        .plan(guarded(node("a", NodeKind.AUTOMATED_TASK))).asCalled(caught));
  }

  private static Graph calling(Node... boundaries) {
    Node called = InterpreterChildRunsTest.called();
    return guarded(called, boundaries);
  }

  private static RunDriver waitingChild(Graph drawn) {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("1.0", 1.0);
    return RunDriver.startedWithChildRuns(drawn, expressions);
  }

  private static RunEvent childFailure(RunDriver run) {
    return new RunEvent.ChildFinished("sp", run.state().tokens().get(0).id(),
        Map.of(), new RunError(STOCK_CODE, STOCK_NAME, Map.of()));
  }

  @Test
  void theErrorOfAChildIsCaughtOnTheCallingStep() {
    RunDriver run = waitingChild(
        calling(catching("b", "sp", "estoque")));

    run.apply(childFailure(run));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(RunEffect.ErrorOrigin.CHILD,
        run.effect(RunEffect.ErrorThrown.class).origin());
  }

  @Test
  void theErrorOfAChildWithoutCatchLeavesTheCallingStepFailed() {
    RunDriver run = waitingChild(calling());

    run.apply(childFailure(run));

    assertEquals(List.of("sp"), run.refs());
    assertEquals(RunToken.State.FAILED,
        run.state().tokens().get(0).state());
    assertEquals(RunEffect.ErrorOrigin.CHILD,
        run.effect(RunEffect.ErrorUnresolved.class).origin());
    run.apply(complete("sp"));
    run.assertFinishedWith("Erro sem captura");
  }
}
