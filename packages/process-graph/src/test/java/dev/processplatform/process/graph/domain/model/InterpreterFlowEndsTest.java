package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.chain;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.milestone;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * O marco do lançamento sem gatilho e o desfecho de quem termina em mais de um
 * Fim.
 */
class InterpreterFlowEndsTest {

  private static final String REJECTED = "Recusado";

  private static Node rejecting(String id) {
    return end(id).with(NodeField.OUTCOME, "rejected");
  }

  private static List<RunEffect.PathEnded> endedPaths(RunDriver run) {
    return run.effects().stream()
        .filter(RunEffect.PathEnded.class::isInstance)
        .map(RunEffect.PathEnded.class::cast).toList();
  }

  @Test
  void theMilestoneIsRecordedAndTheTokenGoesOnInTheSameStep() {
    RunDriver run = RunDriver
        .started(chain(milestone("m", "Separação"), task("t")));

    assertEquals(new RunEffect.MilestoneReached("m", "m", "Separação"),
        run.effect(RunEffect.MilestoneReached.class));
    assertEquals(new RunState.Milestone("Separação", 1),
        run.state().milestone());
    assertEquals(List.of("t"), run.refs());
  }

  @Test
  void aThrowEventWithoutTriggerAndWithoutMilestoneOnlyPasses() {
    RunDriver run = RunDriver
        .started(chain(TestGraphs.node("m", NodeKind.THROW_EVENT), task("t")));

    assertNull(run.state().milestone());
    assertFalse(run.effects().stream()
        .anyMatch(RunEffect.MilestoneReached.class::isInstance));
    assertEquals(List.of("s:out", "m:out"), run.state().takenExits());
    assertEquals(List.of("t"), run.refs());
  }

  @Test
  void theRunEndsWhenThereIsNoTokenLeft() {
    RunDriver run = RunDriver
        .started(parallel(List.of(task("a")), List.of(task("b"))));

    run.apply(complete("a"));

    assertEquals(List.of("b"), run.refs());
    assertEquals(RunState.Status.RUNNING, run.state().status());
    assertNull(run.state().outcome());

    run.apply(complete("b"));

    run.assertFinishedWith("Concluído");
  }

  @Test
  void theLastEndReachedGivesTheOutcome() {
    Graph drawing = parallel(List.of(task("a"), rejecting("r")),
        List.of(task("b")));

    RunDriver.started(drawing).apply(complete("b")).apply(complete("a"))
        .assertFinishedWith(REJECTED);
    RunDriver.started(drawing).apply(complete("a")).apply(complete("b"))
        .assertFinishedWith("Concluído");
  }

  @Test
  void twoEndsReachedInTheSameStepFollowTheOrderOfTheDrawing() {
    RunDriver run = RunDriver
        .started(parallel(List.of(end("x")), List.of(rejecting("r"))));

    run.assertFinishedWith(REJECTED);
    assertEquals(List.of("x", "r"),
        endedPaths(run).stream().map(RunEffect.PathEnded::step).toList());
  }

  @Test
  void theEndOfASubprocessDoesNotGiveTheOutcomeOfTheRun() {
    Node inner = subprocess("sp",
        parallel(List.of(rejecting("r")), List.of(task("i"))));

    RunDriver run = RunDriver.started(chain(inner));
    assertEquals(List.of("sp", "sp/i"), run.refs());

    run.apply(complete("sp/i"));

    run.assertFinishedWith("Concluído");
  }
}
