package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class InterpreterTest {

  @Test
  void startsAtTheStartAndOpensTheFirstTask() {
    RunDriver run = RunDriver.started(around(task("t")));

    assertEquals(List.of(new RunEffect.ProcessStarted(),
        new RunEffect.StepOpened("t", "token-1", NodeKind.TASK, "t",
            RunStep.Waiting.PERSON)),
        run.effects());
    assertEquals(List.of(new RunToken("token-1", "t",
        RunToken.State.PENDING)), run.state().tokens());
    assertEquals(List.of("s:out"), run.state().takenExits());
    assertEquals(RunState.Status.RUNNING, run.state().status());
  }

  @Test
  void completesATaskAndFinishesWithTheOutcomeOfTheEnd() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), task("t"),
            node("e", NodeKind.END).with(NodeField.OUTCOME, "rejected")),
        List.of(link("s", "t"), link("t", "e")));

    RunDriver run = RunDriver.started(drawing).apply(complete("t"));

    run.assertFinishedWith("Recusado");
    assertEquals(List.of(
        new RunEffect.StepResolved("t", "t", RunEffect.ResolvedBy.PERSON,
            List.of(), List.of(), null),
        new RunEffect.PathEnded("e", "e",
            new RunStep.Outcome("rejected", "Recusado")),
        new RunEffect.ProcessFinished(
            new RunStep.Outcome("rejected", "Recusado"))),
        run.effects());
    assertEquals(List.of(), run.state().tokens());
  }

  @Test
  void anEndWithoutOutcomeFinishesAsCompleted() {
    Graph drawing = graph(List.of(node("s", NodeKind.START),
        node("e", NodeKind.END)), List.of(link("s", "e")));

    RunDriver.started(drawing).assertFinishedWith("Concluído");
  }

  @Test
  void theOtherOutcomeUsesTheWrittenName() {
    Node named = node("e", NodeKind.END).with(NodeField.OUTCOME, "other")
        .with(NodeField.OUTCOME_LABEL, " Desistência ");
    Node unnamed = node("e", NodeKind.END).with(NodeField.OUTCOME, "other");
    Node unknown = node("e", NodeKind.END).with(NodeField.OUTCOME, "lost");

    RunDriver.started(startTo(named)).assertFinishedWith("Desistência");
    RunDriver.started(startTo(unnamed)).assertFinishedWith("Outro");
    RunDriver.started(startTo(unknown)).assertFinishedWith("Concluído");
  }

  @Test
  void aPathWithoutContinuationEndsAsOther() {
    Graph drawing = graph(List.of(node("s", NodeKind.START), task("t")),
        List.of(link("s", "t")));

    RunDriver run = RunDriver.started(drawing).apply(complete("t"));

    run.assertFinishedWith("Caminho sem continuação");
    assertEquals(List.of("s:out", "t:out"), run.state().takenExits());
  }

  @Test
  void aStartWithoutLinkEndsRightAway() {
    Graph drawing = graph(List.of(node("s", NodeKind.START)), List.of());

    RunDriver.started(drawing).assertFinishedWith("Caminho sem continuação");
  }

  @Test
  void anExitIntoAnAnnotationLeadsNowhere() {
    Graph drawing = graph(List.of(node("s", NodeKind.START),
        node("n", NodeKind.ANNOTATION)), List.of(link("s", "n")));

    RunDriver.started(drawing).assertFinishedWith("Caminho sem continuação");
  }

  @Test
  void refusesADrawingWithoutStart() {
    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .start(RunGraphs.plan(graph(List.of(task("t")), List.of())));

    assertEquals(RunRefusal.MISSING_START, assertInstanceOf(
        InterpreterResult.Refused.class, result).refusal());
  }

  @Test
  void refusesAnyEventAfterTheEnd() {
    RunDriver run = RunDriver.started(around(task("t"))).apply(complete("t"));

    assertEquals(RunRefusal.NOT_RUNNING, run.refuse(complete("t")));
  }

  @Test
  void refusesAStepThatIsNotInTheProcess() {
    RunDriver run = RunDriver.started(around(task("t")));

    assertEquals(RunRefusal.UNKNOWN_STEP, run.refuse(complete("x")));
    assertEquals(RunRefusal.UNKNOWN_STEP, run.refuse(complete("t/x")));
  }

  @Test
  void refusesAStepWithoutTokenAndATokenThatMoved() {
    RunDriver run = RunDriver.started(around(task("t")));

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(complete("e")));
    assertEquals(RunRefusal.UNKNOWN_TOKEN, run.refuse(
        new RunEvent.Complete("t", "token-9", Map.of(), null)));
    run.apply(new RunEvent.Complete("t", "token-1", Map.of(), null));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void refusesTheWrongActionForTheStep() {
    Node decision = gateway("d", NodeKind.DECISION, RunGraphs.branch("a",
        null), RunGraphs.branch("b", null));
    RunDriver onTask = RunDriver.started(around(task("t")));
    RunDriver onDecision = RunDriver.started(around(decision));

    assertEquals(RunRefusal.NOTHING_TO_CHOOSE,
        onTask.refuse(choose("t", "out")));
    assertEquals(RunRefusal.CHOICE_EXPECTED, onDecision.refuse(complete("d")));
  }

  @Test
  void refusesAndExplainsTheFieldsThatAreMissingOrWrong() {
    Node form = withFields(task("t"), required("a", "text"),
        required("b", "number"), RunGraphs.field("c", "number"));
    RunDriver run = RunDriver.started(around(form));

    RunRefusal missing = run.refuse(complete("t", Map.of("c", "dez")));

    assertEquals("missing-fields", missing.code());
    assertEquals("Preencha os campos obrigatórios: Campo a, Campo b. "
        + "Corrija o valor dos campos: Campo c.", missing.message());
    assertEquals(new RunRefusal("invalid-fields",
        "Corrija o valor dos campos: Campo c."),
        run.refuse(complete("t", Map.of("a", "x", "b", "1", "c", "dez"))));
  }

  @Test
  void keepsTheValuesByTheKeyOfTheField() {
    Node form = withFields(task("Pedido"),
        RunGraphs.field("f1", "number").withKey("valor"),
        StepField.of("f2", "Data da compra", "date"));
    RunDriver run = RunDriver.started(around(form));

    run.apply(new RunEvent.Complete("Pedido", null,
        Map.of("f1", " 1500.50 ", "f2", "2026-12-08"), "  ok  "));

    RunStepData data = run.state().data().get("Pedido");
    assertEquals(Map.of("valor", 1500.5, "data_da_compra", "2026-12-08"),
        data.values());
    assertEquals("ok", data.note());
    assertEquals(List.of(new RunEffect.Entry("Campo f1", "1500.50"),
        new RunEffect.Entry("Data da compra", "08/12/2026")),
        run.effect(RunEffect.StepResolved.class).entries());
  }

  @Test
  void reachesTheMilestoneOfTheBoardEachTime() {
    Node marked = task("t").with(NodeField.MILESTONE, " Em análise ");
    Node back = gateway("d", NodeKind.DECISION, RunGraphs.branch("again",
        null), RunGraphs.branch("done", null));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), marked, back, end("e")),
        List.of(link("s", "t"), link("t", "d"), link("d", "again", "t"),
            link("d", "done", "e")));

    RunDriver run = RunDriver.started(drawing);
    assertEquals(new RunEffect.MilestoneReached("t", "t", "Em análise"),
        run.effect(RunEffect.MilestoneReached.class));

    run.apply(complete("t")).apply(choose("d", "again"));

    assertEquals(new RunState.Milestone("Em análise", 2),
        run.state().milestone());
  }

  @Test
  void refusesACycleInWhichNothingWaitsInTheEarlierSemantics() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), node("m1", NodeKind.MERGE),
            node("m2", NodeKind.MERGE)),
        List.of(link("s", "m1"), link("m1", "m2"), link("m2", "m1")));

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .start(RunLevel.of(drawing, PublishedGraphs.none(),
            new Semantics(3)));

    assertEquals(RunRefusal.ENDLESS_LOOP, assertInstanceOf(
        InterpreterResult.Refused.class, result).refusal());
  }

  @Test
  void aParallelSplitWithoutBranchesEndsThePath() {
    RunDriver run = RunDriver
        .started(around(node("p", NodeKind.PARALLEL_SPLIT)));

    run.assertFinishedWith("Caminho sem continuação");
  }

  @Test
  void anEventWithoutValuesHasNone() {
    assertEquals(Map.of(), new RunEvent.Complete("t", null, null, null)
        .values());
  }

  @Test
  void aChoiceWithoutExitsEndsThePath() {
    RunDriver run = RunDriver.started(around(node("d", NodeKind.DECISION)));

    run.assertFinishedWith("Caminho sem continuação");
  }

  @Test
  void leavesTheReceivedStateIntact() {
    RunDriver run = RunDriver.started(around(task("t")));
    RunState before = run.state();

    run.apply(complete("t"));

    List<RunToken> tokens = before.tokens();

    assertEquals(RunState.Status.RUNNING, before.status());
    assertEquals(1, tokens.size());
    assertThrows(UnsupportedOperationException.class, tokens::clear);
  }

  @Test
  void ignoresTokensOutsideTheProcess() {
    RunLevel plan = RunGraphs.plan(around(task("t")));
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-1", "t", RunToken.State.PENDING),
            new RunToken("token-2", "x", RunToken.State.WAITING),
            new RunToken("token-3", "y", RunToken.State.SCOPE)),
        4, List.of(), Map.of(), null, null);

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .apply(plan, state, complete("t"));

    RunState next = assertInstanceOf(InterpreterResult.Accepted.class,
        result).state();
    assertEquals(List.of("x", "y"),
        next.tokens().stream().map(RunToken::ref).toList());
    assertNull(next.outcome());
  }

  private static Graph startTo(Node ending) {
    return graph(List.of(node("s", NodeKind.START), ending),
        List.of(link("s", ending.id())));
  }
}
