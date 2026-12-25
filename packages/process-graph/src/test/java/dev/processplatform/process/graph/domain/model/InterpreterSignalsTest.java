package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.startedWithoutClocks;
import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.timeout;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class InterpreterSignalsTest {

  @Test
  void anActivityResultCompletesTheActivityWithTheValues() {
    Node activity = withFields(node("a", NodeKind.AUTOMATED_TASK),
        RunGraphs.field("protocolo", "text"));
    RunDriver run = RunDriver.started(around(activity));
    assertEquals(RunStep.Waiting.ACTIVITY,
        run.effect(RunEffect.StepOpened.class).waiting());

    run.apply(new RunEvent.ActivityResult("a", null,
        Map.of("protocolo", "P-1")));

    assertEquals(RunEffect.ResolvedBy.ACTIVITY,
        run.effect(RunEffect.StepResolved.class).by());
    assertEquals(Map.of("campo_protocolo", "P-1"), run.values("a"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void refusesAnActivityResultOnATaskOfAPerson() {
    RunDriver run = RunDriver.started(around(task("t")));

    assertEquals(RunRefusal.NOT_AN_ACTIVITY, run.refuse(
        new RunEvent.ActivityResult("t", null, Map.of())));
  }

  @Test
  void aDeadlineCompletesTheTimer() {
    RunDriver run = RunDriver.started(around(node("w", NodeKind.TIMER)));
    assertEquals(RunStep.Waiting.TIME,
        run.effect(RunEffect.StepOpened.class).waiting());

    run.apply(new RunEvent.DeadlineReached("w", null, null));

    assertEquals(RunEffect.ResolvedBy.DEADLINE,
        run.effect(RunEffect.StepResolved.class).by());
    run.assertFinishedWith("Concluído");
  }

  @Test
  void aDeadlineExpiresTheWaitForEvent() {
    RunDriver run = RunDriver.started(waitFor(
        node("w", NodeKind.WAIT_EVENT).with(NodeField.DEADLINE, hours(2))));

    run.apply(new RunEvent.DeadlineReached("w", null, null));

    assertEquals(List.of("late"), run.refs());
    assertEquals("Prazo expirado", run.state().data().get("w").exit());
  }

  @Test
  void aDeadlineExpiresTheHumanTaskWithADueIn() {
    Node human = RunGraphs.withFields(node("h", NodeKind.HUMAN_TASK),
        RunGraphs.required("nota", "text")).with(NodeField.DUE_IN, hours(8));
    RunDriver run = RunDriver.started(attended(human, Ports.SINGLE_OUTPUT));

    run.apply(new RunEvent.DeadlineReached("h", null, null));

    RunEffect.StepResolved resolved = run
        .effect(RunEffect.StepResolved.class);
    assertEquals(RunEffect.ResolvedBy.DEADLINE, resolved.by());
    assertEquals(List.of(new RunEffect.ExitTaken(Ports.EXPIRED,
        "Prazo expirado", null)), resolved.exits());
    assertEquals(List.of(), resolved.entries());
    assertEquals(List.of("late"), run.refs());
    assertEquals("Prazo expirado", run.state().data().get("h").exit());
    assertEquals(Map.of(), run.values("h"));
  }

  @Test
  void aDeadlineExpiresTheApprovalWithADueInThatNoPersonChooses() {
    Node approval = node("h", NodeKind.APPROVAL).with(NodeField.DUE_IN,
        hours(8));
    RunDriver run = RunDriver.started(attended(approval, Ports.APPROVED));

    assertEquals(RunRefusal.INVALID_EXIT,
        run.refuse(choose("h", Ports.EXPIRED)));
    run.apply(new RunEvent.DeadlineReached("h", null, null));

    assertEquals(List.of("late"), run.refs());
    assertEquals(RunEffect.ResolvedBy.DEADLINE,
        run.effect(RunEffect.StepResolved.class).by());
  }

  @Test
  void theDueInExpiresBeforeAnyTimeoutExceptionUnlessOneIsChosen() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        hours(8));
    Graph drawing = withException(attended(human, Ports.SINGLE_OUTPUT),
        timeout("fast", "h", new Duration(30, "minutes")));

    RunDriver byDueIn = RunDriver.started(drawing)
        .apply(new RunEvent.DeadlineReached("h", null, null));
    RunDriver byException = RunDriver.started(drawing)
        .apply(new RunEvent.DeadlineReached("h", null, "fast"));

    assertEquals(List.of("late"), byDueIn.refs());
    assertEquals(List.of("handle-fast"), byException.refs());
  }

  @Test
  void anInvalidDueInLeavesTheDeadlineToTheTimeoutException() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        new Duration(0, "hours"));
    Graph drawing = attended(human, Ports.SINGLE_OUTPUT);

    assertEquals(RunRefusal.NO_DEADLINE, RunDriver.started(drawing)
        .refuse(new RunEvent.DeadlineReached("h", null, null)));
    RunDriver run = startedWithoutClocks(withException(drawing,
        timeout("fast", "h", hours(1))));
    run.apply(new RunEvent.DeadlineReached("h", null, null));
    assertEquals(List.of("handle-fast"), run.refs());
  }

  @Test
  void theDeadlineOfTheStepIsNotTheOneOfItsBoundariesThatHaveAClock() {
    RunDriver run = RunDriver
        .started(guarded(timeout("fast", "h", hours(1))));

    assertEquals(RunRefusal.NO_DEADLINE,
        run.refuse(new RunEvent.DeadlineReached("h", null, null)));
  }

  @Test
  void onlyAStepThatWaitsForAnActionExpires() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        hours(8));
    RunLevel plan = RunGraphs.plan(attended(human, Ports.SINGLE_OUTPUT));
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-1", "h", RunToken.State.WAITING)), 2,
        List.of(), Map.of(), null, null);

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .apply(plan, state, new RunEvent.DeadlineReached("h", null, null));

    assertEquals(RunRefusal.NOT_ACTIONABLE,
        assertInstanceOf(InterpreterResult.Refused.class, result).refusal());
  }

  @Test
  void aMessageFollowsTheReceivedExit() {
    RunDriver run = RunDriver.started(waitFor(node("w", NodeKind.WAIT_EVENT)));
    assertEquals(RunStep.Waiting.MESSAGE,
        run.effect(RunEffect.StepOpened.class).waiting());

    run.apply(new RunEvent.MessageReceived("w", null));

    assertEquals(List.of("ok"), run.refs());
    assertEquals(RunEffect.ResolvedBy.MESSAGE,
        run.effect(RunEffect.StepResolved.class).by());
  }

  @Test
  void aWaitWithoutAValidDeadlineCannotExpire() {
    Node invalid = node("w", NodeKind.WAIT_EVENT).with(NodeField.DEADLINE,
        new Duration(0, "hours"));
    RunDriver run = RunDriver.started(waitFor(invalid));

    assertEquals(RunRefusal.INVALID_EXIT,
        run.refuse(RunDriver.choose("w", Ports.EXPIRED)));
    assertEquals(RunRefusal.NO_DEADLINE,
        run.refuse(new RunEvent.DeadlineReached("w", null, null)));
  }

  @Test
  void refusesAMessageOnAStepThatDoesNotWaitForOne() {
    RunDriver run = RunDriver.started(around(task("t")));

    assertEquals(RunRefusal.NO_MESSAGE,
        run.refuse(new RunEvent.MessageReceived("t", null)));
  }

  @Test
  void aDeadlineRaisesTheTimeoutExceptionThatExpiresFirst() {
    RunDriver run = startedWithoutClocks(guarded(
        exception("error", "h"),
        timeout("slow", "h", hours(2)),
        timeout("fast", "h", new Duration(30, "minutes")),
        timeout("tied", "h", new Duration(30, "minutes"))));

    run.apply(new RunEvent.DeadlineReached("h", null, null));

    assertEquals("fast",
        run.effect(RunEffect.ExceptionRaised.class).exception());
    assertEquals(List.of("handle-fast"), run.refs());
  }

  @Test
  void aDeadlineRaisesTheChosenTimeoutException() {
    RunDriver run = RunDriver.started(guarded(exception("error", "h"),
        timeout("slow", "h", hours(2)),
        timeout("broken", "h", new Duration(0, "hours"))));

    assertEquals(RunRefusal.UNKNOWN_EVENT,
        run.refuse(new RunEvent.DeadlineReached("h", null, "nope")));
    assertEquals(RunRefusal.NOT_BY_TIME,
        run.refuse(new RunEvent.DeadlineReached("h", null, "error")));

    run.apply(new RunEvent.DeadlineReached("h", null, "slow"));
    assertEquals(List.of("handle-slow"), run.refs());
  }

  @Test
  void aStepWithoutDeadlineRefusesIt() {
    RunDriver run = RunDriver.started(guarded(exception("error", "h"),
        timeout("broken", "h", new Duration(0, "hours"))));

    assertEquals(RunRefusal.NO_DEADLINE,
        run.refuse(new RunEvent.DeadlineReached("h", null, null)));
  }

  @Test
  void aNonInterruptingExceptionOpensAnotherPathAndKeepsTheStep() {
    Node aside = exception("note", "h").with(NodeField.INTERRUPTING, false);
    RunDriver run = RunDriver.started(guarded(aside));

    run.apply(raise("h", "note"));

    assertEquals(List.of("h", "handle-note"), run.refs());
    assertFalse(run.effect(RunEffect.ExceptionRaised.class).interrupting());
    run.apply(complete("h")).apply(complete("handle-note"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void refusesAnExceptionTheStepDoesNotHave() {
    RunDriver run = RunDriver.started(guarded(exception("error", "h")));

    assertEquals(RunRefusal.UNKNOWN_EVENT, run.refuse(raise("h", "other")));
  }

  /**
   * Espera por evento com uma tarefa em cada saída: {@code ok} e {@code late}.
   */
  private static Graph waitFor(Node wait) {
    return graph(
        List.of(node("s", NodeKind.START), wait, task("ok"), task("late"),
            end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "ok"),
            link("w", Ports.EXPIRED, "late"), link("ok", "e"),
            link("late", "e")));
  }

  /**
   * O nó {@code h} entre o Início e o Fim, com a saída dada levando a
   * {@code ok} e o prazo expirado levando a {@code late}.
   */
  private static Graph attended(Node node, String doneExit) {
    return graph(
        List.of(node("s", NodeKind.START), node, task("ok"), task("late"),
            end("e")),
        List.of(link("s", "h"), link("h", doneExit, "ok"),
            link("h", Ports.EXPIRED, "late"), link("ok", "e"),
            link("late", "e")));
  }

  /** O desenho com a exceção presa, levando a {@code handle-<exceção>}. */
  private static Graph withException(Graph drawing, Node exception) {
    List<Node> nodes = new ArrayList<>(drawing.nodes());
    List<Edge> edges = new ArrayList<>(drawing.edges());
    nodes.add(exception);
    nodes.add(task("handle-" + exception.id()));
    edges.add(link(exception.id(), "handle-" + exception.id()));
    edges.add(link("handle-" + exception.id(), "e"));
    return graph(nodes, edges);
  }

  /**
   * Tarefa humana {@code h} com as exceções dadas, cada uma levando a uma
   * tarefa {@code handle-<exceção>}.
   */
  private static Graph guarded(Node... exceptions) {
    List<Node> nodes = new ArrayList<>(List.of(
        node("s", NodeKind.START), node("h", NodeKind.HUMAN_TASK), end("e")));
    List<Edge> edges = new ArrayList<>(
        List.of(link("s", "h"), link("h", "e")));
    for (Node exception : exceptions) {
      nodes.add(exception);
      nodes.add(task("handle-" + exception.id()));
      edges.add(link(exception.id(), "handle-" + exception.id()));
      edges.add(link("handle-" + exception.id(), "e"));
    }
    return graph(nodes, edges);
  }
}
