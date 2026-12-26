package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.defining;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.due;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.WITHOUT_FLOW_EVENTS;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.terminating;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** O fim de término: o que ele encerra, o que segue e o que ele registra. */
class InterpreterTerminateTest {

  private static final String DONE = "Concluído";

  private static RunEffect.ScopeTerminated terminated(RunDriver run) {
    return run.effect(RunEffect.ScopeTerminated.class);
  }

  private static boolean has(RunDriver run, Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  private static int position(RunDriver run, Class<? extends RunEffect> type) {
    return run.effects().indexOf(run.effect(type));
  }

  /** A tarefa "t", que leva ao término "x", ao lado do que segue em curso. */
  private static Graph besides(Node other) {
    return parallel(List.of(task("t"), terminating("x")), List.of(other));
  }

  @Test
  void endsTheRunAndEveryOtherPathInTheSameStep() {
    RunDriver run = RunDriver.started(besides(task("other")));
    assertEquals(List.of("t", "other"), run.refs());

    run.apply(complete("t"));

    run.assertFinishedWith(CANCELLED);
    assertEquals(List.of(), run.refs());
    assertEquals(
        new RunEffect.ScopeTerminated(null, "x", "x", List.of(), 1, 0, 0),
        terminated(run));
  }

  @Test
  void recordsTheTerminationBeforeTheEndOfThePathAndOfTheRun() {
    RunDriver run = RunDriver.started(besides(task("other")));

    run.apply(complete("t"));

    int level = position(run, RunEffect.ScopeTerminated.class);
    int path = position(run, RunEffect.PathEnded.class);
    assertTrue(level < path);
    assertTrue(path < position(run, RunEffect.ProcessFinished.class));
  }

  @Test
  void aloneInTheRunItEndsOnlyItsOwnPath() {
    RunDriver run = RunDriver.started(parallel(List.of(terminating("x"))));

    run.assertFinishedWith(CANCELLED);
    assertEquals(
        new RunEffect.ScopeTerminated(null, "x", "x", List.of(), 0, 0, 0),
        terminated(run));
  }

  @Test
  void anEndWithoutTheTriggerTerminatesNothing() {
    RunDriver run = RunDriver.started(FlowEventGraphs.chain(task("t")));

    run.apply(complete("t"));

    run.assertFinishedWith(DONE);
    assertFalse(has(run, RunEffect.ScopeTerminated.class));
  }

  @Test
  void saysWhichActivitiesWereRunning() {
    RunDriver run = RunDriver.started(besides(request("a")));
    String activity = run.state().tokens().get(1).id();

    run.apply(complete("t"));

    assertEquals(List.of(activity), terminated(run).cancelledActivities());
    assertEquals(1, terminated(run).cancelledSteps());
  }

  @Test
  void theItemsOfAForEachLeaveWithIt() {
    RunDriver run = RunDriver.started(besides(BoundaryGraphs.forEach("fe", 2)),
        BoundaryGraphs.listing("a", "b", "c"));
    run.apply(complete("fe"));

    run.apply(complete("t"));

    run.assertFinishedWith(CANCELLED);
    assertEquals(1, terminated(run).cancelledSteps());
    assertEquals(2, terminated(run).cancelledItems());
    assertEquals(Map.of(), run.state().collections());
  }

  @Test
  void whatIsInsideASubprocessLeavesWithItAndIsCountedOnce() {
    RunDriver run = RunDriver
        .started(besides(subprocess("sp", around(task("inner")))));
    assertEquals(List.of("t", "sp", "sp/inner"), run.refs());

    run.apply(complete("t"));

    run.assertFinishedWith(CANCELLED);
    assertEquals(1, terminated(run).cancelledSteps());
  }

  @Test
  void theOutsideLevelGoesOnWhenASubprocessTerminates() {
    Graph drawing = parallel(
        List.of(subprocess("sp", besides(task("other"))), task("after")),
        List.of(task("beside")));
    RunDriver run = RunDriver.started(drawing);

    run.apply(complete("sp/t"));

    assertEquals(List.of("beside", "after"), run.refs());
    assertEquals(new RunEffect.ScopeTerminated("sp", "sp/x", "x", List.of(), 1,
        0, 0), terminated(run));
    assertTrue(has(run, RunEffect.SubprocessFinished.class));
    run.apply(complete("beside")).apply(complete("after"));
    run.assertFinishedWith(DONE);
  }

  @Test
  void aBoundaryDoesNotCatchTheTerminationOfTheSubprocess() {
    RunDriver run = RunDriver.started(ErrorGraphs.guarded(
        subprocess("sp", besides(task("other"))),
        ErrorGraphs.catching("b", "sp", null)));

    run.apply(complete("sp/t"));

    assertEquals(List.of("after"), run.refs());
    assertFalse(has(run, RunEffect.ErrorCaught.class));
  }

  @Test
  void theClockOfTheSubprocessLeavesWithIt() {
    RunDriver run = RunDriver.started(MessageGraphs.guarded(
        subprocess("sp", besides(task("other"))),
        after("b", "sp", "PT30M")));
    assertEquals(1, run.state().boundaryTimers().size());

    run.apply(complete("sp/t"));

    assertEquals(List.of(), run.state().boundaryTimers());
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(due("sp", "b")));
  }

  @Test
  void dropsTheArrivalsOfItsLevelThatWereOnTheWay() {
    RunDriver run = RunDriver.started(
        parallel(List.of(terminating("x")), List.of(task("late"))));

    run.assertFinishedWith(CANCELLED);
    assertEquals(1, terminated(run).droppedArrivals());
    assertFalse(has(run, RunEffect.StepOpened.class));
  }

  @Test
  void whatArrivedBeforeItInTheSameStepIsAlsoEnded() {
    RunDriver run = RunDriver.started(
        parallel(List.of(task("early")), List.of(terminating("x"))));

    run.assertFinishedWith(CANCELLED);
    assertEquals("early", run.effect(RunEffect.StepOpened.class).step());
    assertEquals(1, terminated(run).cancelledSteps());
    assertEquals(0, terminated(run).droppedArrivals());
  }

  @Test
  void dropsOnlyTheArrivalsOfItsOwnLevel() {
    Graph inner = parallel(List.of(terminating("x")), List.of(task("late")));
    RunDriver run = RunDriver.started(
        parallel(List.of(subprocess("sp", inner)), List.of(task("beside"))));

    assertEquals(List.of("beside"), run.refs());
    assertEquals("sp", terminated(run).scope());
    assertEquals(1, terminated(run).droppedArrivals());
  }

  @Test
  void theSignalOfTheSameEndStillLeaves() {
    Node both = defining(end("x"),
        EventDefinition.TerminateDefinition.of("tudo"),
        EventDefinition.SignalDefinition.of("sinal", "fechado"));
    RunDriver run = RunDriver.started(
        parallel(List.of(task("t"), both), List.of(task("other"))));

    run.apply(complete("t"));

    run.assertFinishedWith(DONE);
    assertTrue(position(run, RunEffect.SignalThrown.class) < position(run,
        RunEffect.ScopeTerminated.class));
  }

  @Test
  void theErrorOfTheSameEndIsStillCaughtOutside() {
    Node both = defining(end("x"),
        EventDefinition.ErrorDefinition.of("erro", "estoque"),
        EventDefinition.TerminateDefinition.of("tudo"));
    Graph inner = parallel(List.of(task("t"), both), List.of(task("other")));
    RunDriver run = RunDriver
        .started(ErrorGraphs.guarded(subprocess("sp", inner),
            ErrorGraphs.catching("b", "sp", "estoque")));

    run.apply(complete("sp/t"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(1, terminated(run).cancelledSteps());
    assertTrue(has(run, RunEffect.ErrorCaught.class));
  }

  @Test
  void aChildRunLeavesTheParentAsOneStep() {
    Node called = InterpreterChildRunsTest.called();
    RunDriver run = RunDriver.startedWithChildRuns(besides(called),
        new ScriptedExpressions().returning("1.0", 1.0));
    assertEquals(List.of("t", "sp"), run.refs());

    run.apply(complete("t"));

    run.assertFinishedWith(CANCELLED);
    assertEquals(1, terminated(run).cancelledSteps());
    assertEquals(List.of(), terminated(run).cancelledActivities());
  }

  @Test
  void aVersionPublishedBeforeOnlyEndsThePath() {
    RunDriver run = RunDriver.started(RunLevel.of(besides(task("other")),
        PublishedGraphs.none(), WITHOUT_FLOW_EVENTS));

    run.apply(complete("t"));

    assertEquals(List.of("other"), run.refs());
    assertFalse(has(run, RunEffect.ScopeTerminated.class));
    assertNull(run.state().outcome());
  }
}
