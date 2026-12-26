package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.at;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.defining;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.due;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.startedWithoutClocks;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.timeout;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** O relógio das bordas de tempo: arma, vence, troca de ficha e sai. */
class InterpreterBoundaryTimersTest {

  private static final RunTimer HALF_HOUR = new RunTimer(null, "PT30M");

  private static String firstToken(RunDriver run) {
    return run.state().tokens().get(0).id();
  }

  private static List<RunTimer> armedTimes(RunDriver run) {
    return run.state().boundaryTimers().stream().map(RunBoundaryTimer::timer)
        .toList();
  }

  private static <T extends RunEffect> long count(RunDriver run,
      Class<T> type) {
    return run.effects().stream().filter(type::isInstance).count();
  }

  private static RunOpenStep onlyOpen(RunDriver run) {
    return RunOpenSteps.of(run.plan(), run.state(), new ScriptedExpressions())
        .get(0);
  }

  @Test
  void theClockArmsWhenTheActivityStarts() {
    RunDriver run = RunDriver
        .started(guarded(task("t"), after("b", "t", "PT30M")));

    String token = firstToken(run);
    assertEquals(new RunEffect.BoundaryTimerArmed("t", token, "b", "b",
        HALF_HOUR), run.effect(RunEffect.BoundaryTimerArmed.class));
    assertEquals(List.of(new RunBoundaryTimer("t", token, "b", HALF_HOUR)),
        run.state().boundaryTimers());
  }

  @ParameterizedTest
  @MethodSource("dev.processplatform.process.graph.domain.model.BoundaryGraphs#activities")
  void theClockOfEveryActivityInterruptsIt(Node activity) {
    RunDriver run = RunDriver.started(
        guarded(activity, after("b", "t", "PT30M")),
        BoundaryGraphs.listing("a", "b"));

    run.apply(due("t", "b"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(Map.of(), run.state().collections());
  }

  @Test
  void theInterruptingClockSaysWhatItCancelled() {
    RunDriver run = RunDriver.started(
        guarded(TestActivities.request("t"), after("b", "t", "PT30M")));
    String token = firstToken(run);

    run.apply(due("t", "b"));

    assertEquals(new RunEffect.BoundaryTriggered("t", token, "t", "b", "b",
        EventDefinition.Type.TIMER, true, List.of(token), 0),
        run.effect(RunEffect.BoundaryTriggered.class));
    assertEquals(0, count(run, RunEffect.ExceptionRaised.class));
  }

  @Test
  void theClockThatDoesNotInterruptOpensAnotherPathOnce() {
    RunDriver run = RunDriver.started(guarded(task("t"),
        nonInterrupting(after("b", "t", "PT30M"))));

    run.apply(due("t", "b"));

    assertEquals(List.of("t", "r-b"), run.refs());
    assertFalse(
        run.effect(RunEffect.BoundaryTriggered.class).interrupting());
    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(RunRefusal.TIMER_NOT_ARMED, run.refuse(due("t", "b")));
    run.apply(complete("t")).apply(complete("r-b")).apply(complete("after"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void eachBoundaryHasItsOwnClock() {
    RunDriver run = RunDriver.started(guarded(task("t"),
        nonInterrupting(after("lembrete", "t", "PT1H")),
        after("prazo", "t", "P1D")));
    assertEquals(2, count(run, RunEffect.BoundaryTimerArmed.class));

    run.apply(due("t", "lembrete"));

    assertEquals(List.of(new RunTimer(null, "P1D")), armedTimes(run));
    run.apply(due("t", "prazo"));
    assertEquals(List.of("r-lembrete", "r-prazo"), run.refs());
  }

  @Test
  void theClockEndsWithTheActivity() {
    RunDriver run = RunDriver
        .started(guarded(task("t"), after("b", "t", "PT30M")));
    String token = firstToken(run);

    run.apply(complete("t"));

    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(RunRefusal.UNKNOWN_TOKEN,
        run.refuse(new RunEvent.DeadlineReached("t", token, "b")));
  }

  @Test
  void aPassThatDoesNotTouchTheActivityKeepsItsClock() {
    Graph drawing = SignalGraphs.withBoundary(
        TestGraphs.graph(
            List.of(node("s", NodeKind.START),
                RunGraphs.split("p", "x", "y"), task("t"), task("u"),
                TestGraphs.end("e")),
            List.of(TestGraphs.link("s", "p"), TestGraphs.link("p", "x", "t"),
                TestGraphs.link("p", "y", "u"), TestGraphs.link("t", "e"),
                TestGraphs.link("u", "e"))),
        after("b", "t", "PT30M"));
    RunDriver run = RunDriver.started(drawing);
    List<RunBoundaryTimer> before = run.state().boundaryTimers();

    run.apply(complete("u"));

    assertEquals(before, run.state().boundaryTimers());
    assertEquals(0, count(run, RunEffect.BoundaryTimerArmed.class));
    assertEquals(0, count(run, RunEffect.BoundaryTimerCarried.class));
  }

  @Test
  void theDateIsTheOneOfTheDrawing() {
    RunDriver run = RunDriver
        .started(guarded(task("t"), at("b", "t", "2020-01-01T08:00")));

    assertEquals(List.of(new RunTimer("2020-01-01T08:00", null)),
        armedTimes(run));
    run.apply(due("t", "b"));
    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theExpressionIsCalculatedWithTheDataBeforeTheActivity() {
    Node order = withFields(task("pedido"),
        field("prazo", "text").withKey("prazo"));
    Graph drawing = SignalGraphs.withBoundary(
        MessageGraphs.sequence(order, task("t")),
        after("b", "t", "etapas.pedido.prazo"));
    RunDriver run = RunDriver.started(drawing);
    assertEquals(List.of(), run.state().boundaryTimers());

    run.apply(complete("pedido", Map.of("prazo", " PT2H ")));

    assertEquals(List.of(new RunTimer(null, "PT2H")), armedTimes(run));
  }

  @Test
  void theDateCanAlsoComeFromAnExpression() {
    ExpressionEngine expressions = new ScriptedExpressions()
        .returning("quando", "2026-12-25T10:00Z");

    RunDriver run = RunDriver.started(
        guarded(task("t"), at("b", "t", "quando")), expressions);

    assertEquals(List.of(new RunTimer("2026-12-25T10:00Z", null)),
        armedTimes(run));
  }

  private static Stream<Node> withoutTime() {
    return Stream.of(after("b", "t", "falha"), after("b", "t", "numero"),
        at("b", "t", "texto"), after("b", "t", null),
        timeout("b", "t", new Duration(0, "hours")));
  }

  @ParameterizedTest
  @MethodSource("withoutTime")
  void withoutAUsableTimeTheActivityGoesOnAndTheTrailSaysWhy(Node boundary) {
    ExpressionEngine expressions = new ScriptedExpressions()
        .failing("falha", "O dado não existe.").returning("numero", 2.0)
        .returning("texto", "amanhã");
    RunDriver run = RunDriver.started(guarded(task("t"), boundary),
        expressions);

    RunEffect.NodeProblem problem = run.effect(RunEffect.NodeProblem.class);
    assertEquals("t", problem.step());
    assertEquals(RunClocks.NOT_EVALUATED, problem.code());
    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(RunRefusal.TIMER_NOT_ARMED, run.refuse(due("t", "b")));
    run.apply(complete("t"));
    assertEquals(0, count(run, RunEffect.NodeProblem.class));
    assertEquals(List.of("after"), run.refs());
  }

  @Test
  void theProblemCarriesTheReasonOfTheExpression() {
    RunDriver run = RunDriver.started(
        guarded(task("t"), after("b", "t", "falha")),
        new ScriptedExpressions().failing("falha", "O dado não existe."));

    assertEquals("Tempo da borda \"b\" não calculado. O dado não existe.",
        run.effect(RunEffect.NodeProblem.class).message());
  }

  @ParameterizedTest
  @CsvSource({
      "90, minutes, PT90M", "8, hours, PT8H", "2, days, P2D",
      "3, weeks, P3W"})
  void theTimeoutOfTheOldFormatArmsTheClock(int amount, String unit,
      String expected) {
    RunDriver run = RunDriver.started(
        guarded(task("t"), timeout("b", "t", new Duration(amount, unit))));

    assertEquals(List.of(new RunTimer(null, expected)), armedTimes(run));
    run.apply(due("t", "b"));
    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void aPersonDoesNotRaiseWhatBelongsToTheClock() {
    RunDriver run = RunDriver.started(guarded(task("t"),
        after("b", "t", "PT30M"), timeout("old", "t", RunGraphs.hours(2)),
        exception("hand", "t")));

    assertEquals(RunRefusal.CLOCK_ONLY, run.refuse(raise("t", "b")));
    assertEquals(RunRefusal.CLOCK_ONLY, run.refuse(raise("t", "old")));

    RunOpenStep open = onlyOpen(run);
    assertEquals(List.of("hand"),
        open.exceptions().stream().map(RunStep.Boundary::id).toList());
    assertEquals(List.of(
        new RunOpenStep.BoundaryTimer("b", "b", true, HALF_HOUR),
        new RunOpenStep.BoundaryTimer("old", "old", true,
            new RunTimer(null, "PT2H"))),
        open.boundaryTimers());
  }

  @Test
  void onlyABoundaryWithAClockExpires() {
    RunDriver run = RunDriver
        .started(guarded(task("t"), exception("hand", "t")));

    assertEquals(RunRefusal.NOT_BY_TIME, run.refuse(due("t", "hand")));
    assertEquals(RunRefusal.UNKNOWN_EVENT, run.refuse(due("t", "nope")));
  }

  @Test
  void aTokenThatWaitsForTheOtherPathsDoesNotTrigger() {
    RunLevel plan = RunGraphs.plan(guarded(task("t"),
        after("b", "t", "PT30M"), exception("hand", "t")));
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-1", "t", RunToken.State.WAITING)), 2,
        List.of(), Map.of(), null, null);
    Interpreter interpreter = new Interpreter(new ScriptedExpressions());

    assertEquals(new InterpreterResult.Refused(RunRefusal.NOT_ACTIONABLE),
        interpreter.apply(plan, state, due("t", "b")));
    assertEquals(new InterpreterResult.Refused(RunRefusal.NOT_ACTIONABLE),
        interpreter.apply(plan, state, raise("t", "hand")));
  }

  @Test
  void theReopenedStepKeepsTheClockOfTheActivation() {
    RunDriver run = RunDriver.started(guarded(
        node("t", NodeKind.HUMAN_TASK), after("b", "t", "PT30M")));
    String before = firstToken(run);

    run.apply(new RunEvent.Reopen("t", before));

    String reopened = firstToken(run);
    assertEquals(new RunEffect.BoundaryTimerCarried("t", reopened, "b",
        before), run.effect(RunEffect.BoundaryTimerCarried.class));
    assertEquals(0, count(run, RunEffect.BoundaryTimerArmed.class));
    assertEquals(List.of(new RunBoundaryTimer("t", reopened, "b", HALF_HOUR)),
        run.state().boundaryTimers());
  }

  @Test
  void theReopenedStepDoesNotArmTheClockThatAlreadyExpired() {
    RunDriver run = RunDriver.started(guarded(
        node("t", NodeKind.HUMAN_TASK),
        nonInterrupting(after("b", "t", "PT30M"))));
    run.apply(due("t", "b"));

    run.apply(new RunEvent.Reopen("t", firstToken(run)));

    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(0, count(run, RunEffect.BoundaryTimerArmed.class));
  }

  @Test
  void theForEachHasOneClockThatFollowsTheOldestOpenItem() {
    RunDriver run = RunDriver.started(
        guarded(BoundaryGraphs.forEach("fe", 2), after("b", "fe", "PT30M")),
        BoundaryGraphs.listing("a", "b", "c"));
    String first = firstToken(run);
    String second = run.state().tokens().get(1).id();
    assertEquals(List.of(new RunBoundaryTimer("fe", first, "b", HALF_HOUR)),
        run.state().boundaryTimers());

    run.apply(new RunEvent.Complete("fe", first, Map.of(), null));

    assertEquals(new RunEffect.BoundaryTimerCarried("fe", second, "b", first),
        run.effect(RunEffect.BoundaryTimerCarried.class));
    assertEquals(List.of(new RunBoundaryTimer("fe", second, "b", HALF_HOUR)),
        run.state().boundaryTimers());
  }

  @Test
  void theClockOfTheForEachCancelsEveryItem() {
    RunDriver run = RunDriver.started(
        guarded(BoundaryGraphs.forEach("fe", 2), after("b", "fe", "PT30M")),
        BoundaryGraphs.listing("a", "b", "c", "d"));
    run.apply(complete("fe"));

    run.apply(due("fe", "b"));

    assertEquals(3,
        run.effect(RunEffect.BoundaryTriggered.class).cancelledItems());
    assertEquals(List.of("r-b"), run.refs());
    assertEquals(Map.of(), run.state().collections());
  }

  @Test
  void theClockThatExpiredInTheForEachDoesNotArmForTheNextItem() {
    RunDriver run = RunDriver.started(
        guarded(BoundaryGraphs.forEach("fe", 1),
            nonInterrupting(after("b", "fe", "PT30M"))),
        BoundaryGraphs.listing("a", "b"));
    run.apply(due("fe", "b"));

    run.apply(complete("fe"));

    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(0, count(run, RunEffect.BoundaryTimerArmed.class));
  }

  @Test
  void anotherActivationOfTheForEachArmsAgain() {
    RunDriver run = RunDriver.started(loopingForEach(),
        BoundaryGraphs.listing("a"));
    assertEquals(1, count(run, RunEffect.BoundaryTimerArmed.class));

    run.apply(complete("fe")).apply(complete("again"));

    assertEquals(1, count(run, RunEffect.BoundaryTimerArmed.class));
    assertEquals(1, run.state().boundaryTimers().size());
  }

  /** O "para cada" que volta por uma tarefa, com a borda de tempo. */
  private static Graph loopingForEach() {
    return SignalGraphs.withBoundary(TestGraphs.graph(
        List.of(node("s", NodeKind.START), BoundaryGraphs.forEach("fe", 1),
            task("again"), TestGraphs.end("e")),
        List.of(TestGraphs.link("s", "fe"), TestGraphs.link("fe", "again"),
            TestGraphs.link("again", "fe"))),
        after("b", "fe", "PT30M"));
  }

  @Test
  void theClockOfTheSubprocessCancelsWhatIsInside() {
    Node subprocess = RunGraphs.subprocess("sp",
        around(TestActivities.request("inner")));
    RunDriver run = RunDriver
        .started(guarded(subprocess, after("b", "sp", "PT30M")));
    String inside = run.state().tokens().get(1).id();

    run.apply(due("sp", "b"));

    assertEquals(List.of(inside), run
        .effect(RunEffect.BoundaryTriggered.class).cancelledActivities());
    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theClockInsideTheSubprocessEndsWithIt() {
    Node subprocess = RunGraphs.subprocess("sp",
        guarded(task("t"), after("in", "t", "PT5M")));
    RunDriver run = RunDriver
        .started(guarded(subprocess, after("out", "sp", "PT30M")));
    assertEquals(List.of("sp", "sp/t"), run.state().boundaryTimers().stream()
        .map(RunBoundaryTimer::step).toList());

    run.apply(due("sp", "out"));

    assertEquals(List.of(), run.state().boundaryTimers());
  }

  @Test
  void theClockInterruptsTheStepThatWaitsForTheChildRun() {
    RunDriver run = RunDriver.startedWithChildRuns(
        guarded(InterpreterChildRunsTest.called(), after("b", "sp", "PT30M")),
        new ScriptedExpressions().returning("1.0", 1.0));

    run.apply(due("sp", "b"));

    assertEquals(List.of("r-b"), run.refs());
  }

  private static ResumeEntry resumeEntry(RunDriver origin,
      ResumeEntry.BoundaryDue... dues) {
    RunState state = origin.state();
    return new ResumeEntry("t", firstToken(origin), state.nextToken(),
        state.takenExits(), state.data(), state.passes(), null, null, null,
        Map.of(), List.of(), null, List.of(dues));
  }

  @Test
  void theMigratedRunArmsTheClockAtTheInstantItAlreadyHad() {
    RunDriver origin = RunDriver
        .started(guarded(task("t"), after("b", "t", "PT30M")));
    Instant dueAt = Instant.parse("2026-12-25T10:00:00Z");

    RunDriver resumed = RunDriver.resumed(origin.plan(),
        resumeEntry(origin, new ResumeEntry.BoundaryDue("b", dueAt)));

    assertEquals(List.of(RunTimer.at(dueAt)), armedTimes(resumed));
  }

  @Test
  void theMigratedRunDoesNotArmTheClockThatAlreadyExpired() {
    RunDriver origin = RunDriver
        .started(guarded(task("t"), after("b", "t", "PT30M")));

    RunDriver resumed = RunDriver.resumed(origin.plan(),
        resumeEntry(origin, new ResumeEntry.BoundaryDue("b", null)));

    assertEquals(List.of(), resumed.state().boundaryTimers());
    assertEquals(0, count(resumed, RunEffect.NodeProblem.class));
  }

  @Test
  void theMigratedRunArmsFromTheStartTheClockItDidNotHave() {
    RunDriver origin = RunDriver
        .started(guarded(task("t"), after("b", "t", "PT30M")));

    RunDriver resumed = RunDriver.resumed(origin.plan(),
        resumeEntry(origin, new ResumeEntry.BoundaryDue("other", null)));

    assertEquals(List.of(HALF_HOUR), armedTimes(resumed));
  }

  @Test
  void theEntryWrittenBeforeTheClocksHasNoDue() {
    ResumeEntry old = new ResumeEntry("t", "token-1", 2, List.of(), Map.of(),
        Map.of(), null, null, null, Map.of(), List.of(), null);

    assertEquals(List.of(), old.boundaryDues());
  }

  @Test
  void anEarlierSemanticsNeverArmsAndLeavesTheTimeoutToAPerson() {
    Graph drawing = guarded(task("t"),
        timeout("old", "t", RunGraphs.hours(2)));
    RunDriver byHand = startedWithoutClocks(drawing);
    assertEquals(List.of(), byHand.state().boundaryTimers());
    assertEquals(0, count(byHand, RunEffect.BoundaryTimerArmed.class));
    assertEquals(List.of("old"), onlyOpen(byHand).exceptions().stream()
        .map(RunStep.Boundary::id).toList());

    byHand.apply(raise("t", "old"));
    RunDriver byDeadline = startedWithoutClocks(drawing)
        .apply(new RunEvent.DeadlineReached("t", null, null));

    assertEquals(List.of("r-old"), byHand.refs());
    assertEquals(List.of("r-old"), byDeadline.refs());
    assertEquals("old",
        byDeadline.effect(RunEffect.ExceptionRaised.class).exception());
  }

  @Test
  void aBoundaryWithTwoTimersKeepsTheFirst() {
    Node boundary = defining(exception("b", "t"),
        EventDefinition.TimerDefinition.after("d1", "PT30M"),
        EventDefinition.TimerDefinition.after("d2", "PT1H"));

    RunStep.Boundary compiled = RunGraphs.plan(guarded(task("t"), boundary))
        .step("t").orElseThrow().boundary("b");

    assertEquals(new BoundaryClock("d1", null, "PT30M"), compiled.clock());
  }

  @Test
  void theTimerBoundaryDoesNotCatchErrors() {
    RunDriver run = RunDriver.started(guarded(
        node("t", NodeKind.AUTOMATED_TASK), after("b", "t", "PT30M")));

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .apply(run.plan(), run.state(),
            new RunEvent.ActivityFailed("t", null, "ANY", Map.of()));

    assertFalse(assertInstanceOf(InterpreterResult.Accepted.class, result)
        .effects().stream().anyMatch(RunEffect.ErrorCaught.class::isInstance));
  }
}
