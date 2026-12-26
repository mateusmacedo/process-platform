package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.due;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.every;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/** A borda de tempo que se repete (ADR 0060). */
class InterpreterBoundaryCyclesTest {

  private static final Instant START = Instant.parse("2026-01-31T12:00:00Z");
  private static final String HOURLY = "R3/PT1H";

  private static RunDriver reminding(String cycle) {
    return RunDriver.started(
        guarded(task("t"), nonInterrupting(every("b", "t", cycle))));
  }

  private static RunTimer occurrence(String cycle, int number,
      Instant startedAt) {
    return new RunTimer(null, null, cycle, number, startedAt);
  }

  private static String firstToken(RunDriver run) {
    return run.state().tokens().get(0).id();
  }

  private static List<RunTimer> armedTimes(RunDriver run) {
    return run.state().boundaryTimers().stream().map(RunBoundaryTimer::timer)
        .toList();
  }

  private static List<RunEffect> clockEffects(RunDriver run) {
    return run.effects().stream()
        .filter(RunEffect.BoundaryEffect.class::isInstance).toList();
  }

  private static ResumeEntry resumeEntry(RunDriver origin,
      ResumeEntry.BoundaryDue due) {
    RunState state = origin.state();
    return new ResumeEntry("t", firstToken(origin), state.nextToken(),
        state.takenExits(), state.data(), state.passes(), null, null, null,
        Map.of(), List.of(), null, List.of(due));
  }

  @Test
  void theFirstOccurrenceArmsWhenTheActivityStarts() {
    RunDriver run = reminding(HOURLY);

    String token = firstToken(run);
    RunTimer first = occurrence(HOURLY, 1, null);
    assertEquals(
        List.of(new RunEffect.BoundaryTimerArmed("t", token, "b", "b", first)),
        clockEffects(run));
    assertEquals(List.of(new RunBoundaryTimer("t", token, "b", first)),
        run.state().boundaryTimers());
  }

  @Test
  void eachOccurrenceFiresAndThenArmsTheNextOne() {
    RunDriver run = reminding(HOURLY);
    String token = firstToken(run);

    run.apply(due("t", "b"));

    assertEquals(
        List.of(
            new RunEffect.BoundaryTriggered("t", token, "t", "b", "b",
                EventDefinition.Type.TIMER, false, List.of(), 0, 1),
            new RunEffect.BoundaryTimerArmed("t", token, "b", "b",
                occurrence(HOURLY, 2, null))),
        clockEffects(run));
    assertEquals(List.of("t", "r-b"), run.refs());
  }

  @Test
  void theCycleStopsAfterItsLastOccurrence() {
    RunDriver run = reminding("R2/PT1H");
    run.apply(due("t", "b")).apply(due("t", "b"));

    assertEquals(2, run.effect(RunEffect.BoundaryTriggered.class).occurrence());
    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(List.of("t", "r-b", "r-b"), run.refs());
    assertEquals(RunRefusal.TIMER_NOT_ARMED, run.refuse(due("t", "b")));
  }

  @Test
  void theCycleWithoutNumberGoesOnWhileTheActivityDoes() {
    RunDriver run = reminding("R/PT1H");
    for (int fired = 1; fired <= 5; fired++) {
      run.apply(due("t", "b"));
      assertEquals(List.of(occurrence("R/PT1H", fired + 1, null)),
          armedTimes(run));
    }

    run.apply(complete("t"));

    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(List.of(), clockEffects(run));
  }

  @ParameterizedTest
  @MethodSource("dev.processplatform.process.graph.domain.model.BoundaryGraphs#activities")
  void theBoundaryThatInterruptsFiresOnlyOnce(Node activity) {
    RunDriver run = RunDriver.started(
        guarded(activity, every("b", "t", HOURLY)),
        BoundaryGraphs.listing("a", "b"));

    run.apply(due("t", "b"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(1, clockEffects(run).size());
    assertEquals(1, run.effect(RunEffect.BoundaryTriggered.class).occurrence());
  }

  @ParameterizedTest
  @MethodSource("dev.processplatform.process.graph.domain.model.BoundaryGraphs#activities")
  void everyActivityCanBeRemindedMoreThanOnce(Node activity) {
    RunDriver run = RunDriver.started(
        guarded(activity, nonInterrupting(every("b", "t", HOURLY))),
        BoundaryGraphs.listing("a", "b"));

    run.apply(due("t", "b")).apply(due("t", "b"));

    assertEquals(2, run.effect(RunEffect.BoundaryTriggered.class).occurrence());
    assertEquals(List.of(occurrence(HOURLY, 3, null)), armedTimes(run));
  }

  @Test
  void theTimeThatDoesNotRepeatHasNoNumber() {
    RunDriver run = RunDriver.started(guarded(task("t"),
        nonInterrupting(BoundaryGraphs.after("b", "t", "PT1H"))));

    run.apply(due("t", "b"));

    assertNull(run.effect(RunEffect.BoundaryTriggered.class).occurrence());
    assertEquals(List.of(), run.state().boundaryTimers());
  }

  @Test
  void theDelayOfAFiringDoesNotMoveTheNextOccurrence() {
    RunDriver run = reminding("R/PT1H").clocksStartedAt(START);

    Instant late = START.plusSeconds(3600 + 1200);
    run.apply(due("t", "b")).clocksStartedAt(late);

    assertEquals(List.of(occurrence("R/PT1H", 2, START)), armedTimes(run));
    assertEquals(START.plusSeconds(7200), armedTimes(run).get(0).dueAt(late));
  }

  @Test
  void everyOccurrenceMissedWhileTheWorkerWasStoppedFiresInOrder() {
    RunDriver run = reminding("R/PT1H").clocksStartedAt(START);
    Instant back = START.plusSeconds(3 * 3600L + 600);

    List<Integer> fired = new ArrayList<>();
    while (!armedTimes(run).get(0).dueAt(back).isAfter(back)) {
      run.apply(due("t", "b")).clocksStartedAt(back);
      fired.add(run.effect(RunEffect.BoundaryTriggered.class).occurrence());
    }

    assertEquals(List.of(1, 2, 3), fired);
    assertEquals(START.plusSeconds(4 * 3600L),
        armedTimes(run).get(0).dueAt(back));
  }

  @Test
  void theWrittenEndStopsTheCycleOnceTheStartIsKnown() {
    RunDriver run = reminding("R/PT1H/2026-01-31T14:00")
        .clocksStartedAt(START.plusSeconds(1));

    run.apply(due("t", "b"));
    assertEquals(1, armedTimes(run).size());
    run.apply(due("t", "b"));

    assertEquals(List.of(), run.state().boundaryTimers());
  }

  @Test
  void theStartOfTheCountIsWrittenOnlyInTheClocksWithoutOne() {
    RunDriver run = RunDriver.started(guarded(task("t"),
        nonInterrupting(every("b", "t", HOURLY)),
        BoundaryGraphs.after("prazo", "t", "P1D")));
    assertEquals(
        List.of(occurrence(HOURLY, 1, START),
            new RunTimer(null, "P1D").startedFrom(START)),
        armedTimes(run.clocksStartedAt(START)));

    RunState again = run.state().clocksStartedAt(START.plusSeconds(60));

    assertEquals(run.state(), again);
  }

  @Test
  void theReopenedStepKeepsTheOccurrenceAndTheStart() {
    RunDriver run = RunDriver.started(guarded(node("t", NodeKind.HUMAN_TASK),
        nonInterrupting(every("b", "t", HOURLY)))).clocksStartedAt(START);
    run.apply(due("t", "b"));
    String before = firstToken(run);

    run.apply(new RunEvent.Reopen("t", before));

    assertEquals(
        List.of(new RunEffect.BoundaryTimerCarried("t",
            run.state().boundaryTimers().get(0).token(), "b", before)),
        clockEffects(run));
    assertEquals(List.of(occurrence(HOURLY, 2, START)), armedTimes(run));
  }

  @Test
  void theForEachHasOneCycleForTheWholeActivation() {
    RunDriver run = RunDriver.started(
        guarded(BoundaryGraphs.forEach("fe", 2),
            nonInterrupting(every("b", "fe", HOURLY))),
        BoundaryGraphs.listing("a", "b", "c"));
    String first = firstToken(run);
    run.apply(due("fe", "b"));
    assertEquals(List.of(new RunBoundaryTimer("fe", first, "b",
        occurrence(HOURLY, 2, null))), run.state().boundaryTimers());

    run.apply(new RunEvent.Complete("fe", first, Map.of(), null));

    assertEquals(List.of(occurrence(HOURLY, 2, null)), armedTimes(run));
  }

  @Test
  void theOpenStepShowsTheOccurrenceItWaitsFor() {
    RunDriver run = reminding(HOURLY);
    run.apply(due("t", "b"));

    RunOpenStep open = RunOpenSteps
        .of(run.plan(), run.state(), new ScriptedExpressions()).get(0);

    assertEquals(List.of(new RunOpenStep.BoundaryTimer("b", "b", false,
        occurrence(HOURLY, 2, null))), open.boundaryTimers());
  }

  @Test
  void theCycleCanComeFromAnExpression() {
    RunDriver run = RunDriver.started(
        guarded(task("t"), nonInterrupting(every("b", "t", "repeticao"))),
        new ScriptedExpressions().returning("repeticao", " R2/P1D "));

    assertEquals(List.of(occurrence("R2/P1D", 1, null)), armedTimes(run));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "P1D | A expressão precisa resultar em repetição em ISO 8601.",
      "R0/P1D | A repetição precisa acontecer ao menos uma vez.",
      "R/PT10S | O intervalo da repetição precisa ser de pelo menos 1 minuto."})
  void theCycleThatDoesNotServeIsReportedAndTheActivityGoesOn(String result,
      String reason) {
    RunDriver run = RunDriver.started(
        guarded(task("t"), nonInterrupting(every("b", "t", "repeticao"))),
        new ScriptedExpressions().returning("repeticao", result));

    RunEffect.NodeProblem problem = run.effect(RunEffect.NodeProblem.class);
    assertEquals(RunClocks.NOT_EVALUATED, problem.code());
    assertTrue(problem.message().endsWith(reason));
    assertEquals(List.of(), run.state().boundaryTimers());
  }

  @Test
  void theMigratedRunGoesOnFromTheMiddleOfTheCycle() {
    RunDriver origin = reminding(HOURLY).clocksStartedAt(START);
    origin.apply(due("t", "b"));
    RunTimer second = armedTimes(origin).get(0);

    RunDriver resumed = RunDriver.resumed(origin.plan(),
        resumeEntry(origin, new ResumeEntry.BoundaryDue("b",
            second.dueAt(START), second)));

    assertEquals(List.of(occurrence(HOURLY, 2, START)), armedTimes(resumed));
    resumed.apply(due("t", "b"));
    assertEquals(List.of(occurrence(HOURLY, 3, START)), armedTimes(resumed));
    resumed.apply(due("t", "b"));
    assertEquals(List.of(), resumed.state().boundaryTimers());
  }

  @Test
  void theMigratedRunWithoutTheCycleFiresOnlyAtItsDue() {
    RunDriver origin = reminding(HOURLY);

    RunDriver resumed = RunDriver.resumed(origin.plan(),
        resumeEntry(origin, new ResumeEntry.BoundaryDue("b", START)));

    assertEquals(List.of(RunTimer.at(START)), armedTimes(resumed));
    resumed.apply(due("t", "b"));
    assertEquals(List.of(), resumed.state().boundaryTimers());
  }
}
