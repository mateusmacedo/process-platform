package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class InterpreterResumeTest {

  private static final Instant DUE = Instant.parse("2026-12-30T12:00:00Z");

  @Test
  void aResumedTaskOpensWithTheOriginalTokenAndNoProcessStart() {
    RunDriver origin = RunDriver.started(around(task("t")));
    RunDriver resumed = RunDriver.resumed(origin.plan(),
        entry(origin, "t", "token-1", null, null));

    assertEquals(List.of(new RunToken("token-1", "t",
        RunToken.State.PENDING)), resumed.state().tokens());
    assertEquals(1, resumed.effects().size());
    assertInstanceOf(RunEffect.StepOpened.class, resumed.effects().get(0));
  }

  @Test
  void aResumedTaskCompletesLikeTheRunThatNeverMigrated() {
    RunDriver origin = RunDriver.started(around(task("t")));
    RunDriver resumed = RunDriver.resumed(origin.plan(),
        entry(origin, "t", "token-1", null, null));

    origin.apply(complete("t"));
    resumed.apply(complete("t"));

    assertEquals(origin.state(), resumed.state());
    assertEquals(origin.effects(), resumed.effects());
  }

  @Test
  void aResumedTimerKeepsItsAbsoluteDueAndCompletesLikeTheOrigin() {
    RunDriver origin = RunDriver.started(around(node("w", NodeKind.TIMER)));
    RunDriver resumed = RunDriver.resumed(origin.plan(),
        entry(origin, "w", "token-1", DUE, null));

    origin.apply(new RunEvent.DeadlineReached("w", null, null));
    resumed.apply(new RunEvent.DeadlineReached("w", null, null));

    assertEquals(origin.state(), resumed.state());
  }

  @Test
  void aResumedTimerWithoutDueIsRefused() {
    RunDriver origin = RunDriver.started(around(node("w", NodeKind.TIMER)));

    assertEquals(RunRefusal.RESUME_DUE, refusal(origin.plan(),
        entry(origin, "w", "token-1", null, null)));
  }

  @Test
  void aResumedEventWaitsForItsSignalLikeTheOrigin() {
    RunDriver origin = RunDriver
        .started(around(node("e", NodeKind.WAIT_EVENT)));
    RunDriver resumed = RunDriver.resumed(origin.plan(),
        entry(origin, "e", "token-1", null, "pedido.aprovado"));

    assertEquals(RunStep.Waiting.MESSAGE,
        resumed.effect(RunEffect.StepOpened.class).waiting());
    origin.apply(new RunEvent.MessageReceived("e", null));
    resumed.apply(new RunEvent.MessageReceived("e", null));

    assertEquals(origin.state(), resumed.state());
  }

  @Test
  void refusesAStepThatIsNotAWait() {
    RunDriver origin = RunDriver.started(around(
        node("a", NodeKind.AUTOMATED_TASK)));

    assertEquals(RunRefusal.RESUME_KIND, refusal(origin.plan(),
        entry(origin, "a", "token-1", null, null)));
  }

  @Test
  void refusesAStepThatDoesNotExist() {
    RunDriver origin = RunDriver.started(around(task("t")));

    assertEquals(RunRefusal.UNKNOWN_STEP, refusal(origin.plan(),
        entry(origin, "x", "token-1", null, null)));
  }

  @Test
  void refusesAStepInsideASubprocess() {
    RunDriver origin = RunDriver.started(around(
        subprocess("sp", around(task("t")))));

    assertEquals(RunRefusal.RESUME_INSIDE_BLOCK, refusal(origin.plan(),
        entry(origin, "sp/t", "token-1", null, null)));
  }

  @Test
  void refusesAStepInsideAParallelBranch() {
    RunLevel plan = RunGraphs.plan(joined());

    assertEquals(RunRefusal.RESUME_IN_PARALLEL, refusal(plan,
        new ResumeEntry("ta", "token-1", 2, List.of(), Map.of(), Map.of(),
            null, null, null)));
  }

  @Test
  void refusesAWaitThatTheVersionDoesNotHave() {
    RunDriver origin = RunDriver.started(around(node("w", NodeKind.TIMER)));
    RunLevel firstSemantics = new RunLevel(origin.plan().startId(),
        origin.plan().steps(), Semantics.FIRST);

    assertEquals(RunRefusal.RESUME_SEMANTICS, refusal(firstSemantics,
        entry(origin, "w", "token-1", DUE, null)));
  }

  @Test
  void refusesATokenIdThatIsNotBelowTheNextNumber() {
    RunDriver origin = RunDriver.started(around(task("t")));

    assertEquals(RunRefusal.RESUME_TOKEN, refusal(origin.plan(),
        new ResumeEntry("t", "token-9", 3, List.of(), Map.of(), Map.of(),
            null, null, null)));
    assertEquals(RunRefusal.RESUME_TOKEN, refusal(origin.plan(),
        new ResumeEntry("t", "ficha", 3, List.of(), Map.of(), Map.of(),
            null, null, null)));
  }

  private static RunRefusal refusal(RunLevel plan, ResumeEntry entry) {
    InterpreterResult result = new Interpreter(
        new ScriptedExpressions()).resume(plan, entry);
    assertInstanceOf(InterpreterResult.Refused.class, result);
    return ((InterpreterResult.Refused) result).refusal();
  }

  private static ResumeEntry entry(RunDriver origin, String step,
      String activationId, Instant dueAt, String eventName) {
    RunState state = origin.state();
    return new ResumeEntry(step, activationId, state.nextToken(),
        state.takenExits(), state.data(), state.passes(), null, dueAt,
        eventName);
  }

  private static Graph joined() {
    return graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb"), node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "j"), link("tb", "j"), link("j", "e")));
  }
}
