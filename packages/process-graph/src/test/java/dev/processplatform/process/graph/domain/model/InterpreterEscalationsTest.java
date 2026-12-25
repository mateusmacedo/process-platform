package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.EscalationGraphs.LATE_CODE;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.LIMIT_CODE;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.catching;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.escalatingEndSubprocess;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.escalatingSubprocess;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class InterpreterEscalationsTest {

  private static Graph rootThrow() {
    return graph(
        List.of(node("s", NodeKind.START),
            throwing("x", NodeKind.THROW_EVENT, "atraso"),
            RunGraphs.task("t"), end("e")),
        List.of(link("s", "x"), link("x", "t"), link("t", "e")))
        .withDeclarations(EscalationGraphs.declarations());
  }

  private static RunDriver inSubprocess(Node... boundaries) {
    return RunDriver.started(
        guarded(escalatingSubprocess("atraso"), boundaries));
  }

  private static Set<String> refs(RunDriver run) {
    return Set.copyOf(run.refs());
  }

  private static boolean has(RunDriver run, Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  @Test
  void anEscalationWithoutCatchIsRecordedAndThePathGoesOn() {
    RunDriver run = RunDriver.started(rootThrow());

    assertEquals(List.of("t"), run.refs());
    assertEquals(LATE_CODE, run.effect(RunEffect.EscalationThrown.class)
        .escalationCode());
    assertEquals("x",
        run.effect(RunEffect.EscalationUnresolved.class).step());
  }

  @Test
  void anInterruptingBoundaryCancelsTheActivityAndKeepsThePayload() {
    Node boundary = ErrorGraphs.capturing(catching("b", "sp", "atraso"),
        "aviso");
    Node thrower = escalatingSubprocess("atraso");
    Graph inner = thrower.data().process();
    List<Node> nodes = new ArrayList<>(inner.nodes());
    nodes.replaceAll(item -> item.id().equals("x")
        ? item.with(NodeField.EVENT_INPUTS,
            List.of(new EventInput("def-x",
                List.of(new DataMapping("m", "motivo", "'sem prazo'")))))
        : item);
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("'sem prazo'", "sem prazo");
    RunDriver run = RunDriver.started(guarded(
        RunGraphs.subprocess("sp", graph(nodes, inner.edges())), boundary),
        expressions);

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(true, run.effect(RunEffect.EscalationCaught.class)
        .interrupting());
    assertEquals("sem prazo", run.values("b").get("aviso.motivo"));
    assertEquals(Map.of("motivo", "sem prazo"),
        RunExpressions.scopeOf(run.plan(), null, run.state().data()).steps()
            .get("aviso"));
  }

  @Test
  void aNonInterruptingBoundaryOpensAnotherPathAndKeepsTheActivity() {
    RunDriver run = inSubprocess(
        nonInterrupting(catching("b", "sp", "atraso")));

    run.apply(complete("sp/t1"));

    assertEquals(Set.of("sp", "sp/t3", "r-b"), refs(run));
    assertFalse(run.effect(RunEffect.EscalationCaught.class)
        .interrupting());

    run.apply(complete("sp/t3"));
    run.apply(complete("r-b"));
    run.apply(complete("after"));

    assertEquals(RunState.Status.COMPLETED, run.state().status());
  }

  @Test
  void theSpecificCodeWinsOverTheCatchAll() {
    RunDriver run = inSubprocess(catching("g", "sp", null),
        catching("b", "sp", "atraso"));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void aBoundaryWithoutCodeCatchesAnyEscalation() {
    RunDriver run = inSubprocess(catching("g", "sp", null));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-g"), run.refs());
  }

  @Test
  void aBoundaryOfAnotherCodeDoesNotCatch() {
    RunDriver run = inSubprocess(catching("b", "sp", "limite"));

    run.apply(complete("sp/t1"));

    assertEquals(Set.of("sp", "sp/t3"), refs(run));
    assertEquals("sp/x",
        run.effect(RunEffect.EscalationUnresolved.class).step());
  }

  @Test
  void anEscalationBoundaryWasNotRaisedByHandBeforeTheClocks() {
    RunDriver run = BoundaryGraphs.startedWithoutClocks(guarded(
        escalatingSubprocess("atraso"), catching("b", "sp", "atraso")));

    assertEquals(RunRefusal.THROWN_ONLY, run.refuse(raise("sp", "b")));
  }

  @Test
  void theEndEventLeavesTheOtherPathsRunning() {
    RunDriver run = RunDriver.started(
        guarded(escalatingEndSubprocess("atraso"),
            nonInterrupting(catching("b", "sp", "atraso"))));

    run.apply(complete("sp/t1"));

    assertEquals(Set.of("sp", "sp/t2", "r-b"), refs(run));
  }

  @Test
  void eachEscalationOfTheSameEventIsCaughtByItsBoundary() {
    RunDriver run = RunDriver.started(
        guarded(escalatingSubprocess("atraso", "limite"),
            catching("b", "sp", "atraso"),
            nonInterrupting(catching("n", "sp", "limite"))));

    run.apply(complete("sp/t1"));

    assertEquals(Set.of("r-n", "r-b"), refs(run));
  }

  @Test
  void anInterruptedActivityDoesNotCatchASecondTime() {
    RunDriver run = RunDriver.started(
        guarded(escalatingSubprocess("atraso", "limite"),
            catching("b", "sp", "atraso"), catching("c", "sp", "limite")));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(LIMIT_CODE, run.effects().stream()
        .filter(RunEffect.EscalationThrown.class::isInstance)
        .map(RunEffect.EscalationThrown.class::cast)
        .reduce((first, second) -> second).orElseThrow().escalationCode());
  }

  @Test
  void theErrorOfTheSameEndPrevailsOverTheInterruptingEscalation() {
    Node end = throwing("x", NodeKind.END, "atraso");
    List<EventDefinition> definitions = new ArrayList<>(
        end.data().eventDefinitions());
    definitions.add(EventDefinition.ErrorDefinition.of("def-err", "estoque"));
    Graph inner = graph(
        List.of(node("is", NodeKind.START), RunGraphs.task("t1"),
            end.with(NodeField.EVENT_DEFINITIONS, definitions)),
        List.of(link("is", "t1"), link("t1", "x")));
    RunDriver run = RunDriver.started(guarded(
        RunGraphs.subprocess("sp", inner), catching("b", "sp", "atraso"),
        ErrorGraphs.catching("r", "sp", "estoque")));

    run.apply(complete("sp/t1"));

    assertEquals(List.of("r-r"), run.refs());
    assertFalse(has(run, RunEffect.EscalationCaught.class));
  }

  @Test
  void anUncaughtEscalationOfACalledRunGoesUpAndTheRunGoesOn() {
    RunDriver run = RunDriver
        .started(RunGraphs.plan(rootThrow()).asCalled());

    assertEquals(List.of("t"), run.refs());
    assertEquals(LATE_CODE,
        run.effect(RunEffect.EscalationPropagated.class).escalationCode());
  }

  private static RunDriver waitingChild(Node... boundaries) {
    return RunDriver.startedWithChildRuns(
        guarded(InterpreterChildRunsTest.called(), boundaries),
        new ScriptedExpressions().returning("1.0", 1.0));
  }

  private static RunEvent childEscalation(RunDriver run) {
    return new RunEvent.ChildEscalated("sp",
        run.state().tokens().get(0).id(),
        new RunEscalation(LATE_CODE, "Atraso", Map.of()));
  }

  @Test
  void theEscalationOfAChildIsCaughtWhileItKeepsRunning() {
    RunDriver run = waitingChild(
        nonInterrupting(catching("b", "sp", "atraso")));

    run.apply(childEscalation(run));

    assertEquals(Set.of("sp", "r-b"), refs(run));
    assertEquals(RunEffect.EscalationOrigin.CHILD,
        run.effect(RunEffect.EscalationThrown.class).origin());
  }

  @Test
  void theInterruptingBoundaryCancelsTheCallingStep() {
    RunDriver run = waitingChild(catching("b", "sp", "atraso"));

    run.apply(childEscalation(run));

    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theUncaughtEscalationOfAChildKeepsTheCallingStepWaiting() {
    RunDriver run = waitingChild();

    run.apply(childEscalation(run));

    assertEquals(List.of("sp"), run.refs());
    assertEquals(RunEffect.EscalationOrigin.CHILD,
        run.effect(RunEffect.EscalationUnresolved.class).origin());
  }

  @Test
  void anEscalationOfAChildIsRefusedOnAStepWithoutChild() {
    RunDriver run = RunDriver.started(rootThrow());

    assertEquals(RunRefusal.NOT_ACTIONABLE,
        run.refuse(new RunEvent.ChildEscalated("t", null,
            new RunEscalation(LATE_CODE, "Atraso", Map.of()))));
  }

  @Test
  void theOlderSemanticsDoesNotThrowEscalations() {
    RunLevel plan = RunLevel.of(rootThrow(), PublishedGraphs.none(),
        new Semantics(3));

    RunDriver run = RunDriver.started(plan);

    assertEquals(List.of("t"), run.refs());
    assertFalse(has(run, RunEffect.EscalationThrown.class));
  }
}
