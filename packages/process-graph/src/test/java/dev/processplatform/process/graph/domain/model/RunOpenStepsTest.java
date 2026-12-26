package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class RunOpenStepsTest {

  private static final ScriptedExpressions EXPRESSIONS = new ScriptedExpressions();

  @Test
  void describesTheTokensThatDoNotWaitForAPerson() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), RunGraphs.subprocess("sp", around(task("it"))),
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "sp"),
            link("ta", "j"), link("sp", "j"), link("j", "e")));
    RunDriver run = RunDriver.started(drawing).apply(complete("ta"));

    List<RunOpenStep> open = RunOpenSteps.of(run.plan(), run.state(),
        EXPRESSIONS);

    RunOpenStep scope = open.get(0);
    assertEquals(RunToken.State.SCOPE, scope.state());
    assertNull(scope.resolution());
    assertNull(scope.waiting());
    RunOpenStep inside = open.get(1);
    assertEquals(List.of("sp"), inside.within());
    assertEquals(RunStep.Resolution.COMPLETE, inside.resolution());
    assertEquals(RunStep.Waiting.PERSON, inside.waiting());
    assertEquals(List.of(), inside.choices());
    assertNull(inside.assignee());
    RunOpenStep waiting = open.get(2);
    assertEquals(RunToken.State.WAITING, waiting.state());
    assertEquals(RunOpenStep.Times.NONE, waiting.times());
    assertNull(waiting.assignee());
  }

  @Test
  void offersTheExitsOfAStepThatChooses() {
    Node approval = node("ok", NodeKind.APPROVAL).with(NodeField.DUE_IN,
        RunGraphs.hours(8)).with(NodeField.ASSIGNEE,
            new Assignee("role", "r-1"));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), approval, task("late"), end("e")),
        List.of(link("s", "ok"), link("ok", Ports.APPROVED, "e"),
            link("ok", Ports.REJECTED, "e"),
            link("ok", Ports.EXPIRED, "late"), link("late", "e")));
    RunDriver run = RunDriver.started(drawing);

    RunOpenStep open = RunOpenSteps
        .of(run.plan(), run.state(), EXPRESSIONS).get(0);

    assertEquals(RunStep.Resolution.CHOOSE, open.resolution());
    assertEquals(List.of(new RunOpenStep.Choice("approved", "Aprovado"),
        new RunOpenStep.Choice("rejected", "Rejeitado")), open.choices());
    assertEquals(RunGraphs.hours(8), open.times().dueIn());
    assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "r-1"),
        open.assignee());
  }

  @Test
  void onlyTheAttendedStepTakesTheCandidatesItWrites() {
    List<Candidate> written = List.of(new Candidate("unit", "u-1"));
    Node approval = node("ok", NodeKind.APPROVAL)
        .with(NodeField.CANDIDATES, written);
    Node plain = task("t").with(NodeField.CANDIDATES, written);

    assertEquals(
        new StepCandidates(
            List.of(new StepCandidate(StepCandidate.Kind.UNIT, "u-1"))),
        openedFirst(approval).candidates());
    assertNull(openedFirst(plain).candidates());
    assertNull(openedFirst(node("h", NodeKind.HUMAN_TASK)).candidates());
  }

  private static RunOpenStep openedFirst(Node step) {
    RunDriver run = RunDriver.started(around(step));
    return RunOpenSteps.of(run.plan(), run.state(), EXPRESSIONS).get(0);
  }

  @Test
  void carriesTheEventThatTheWaitAwaits() {
    Node wait = node("w", NodeKind.WAIT_EVENT)
        .with(NodeField.EVENT_NAME, "pagamento-confirmado")
        .with(NodeField.DEADLINE, RunGraphs.hours(2));
    Graph drawing = graph(List.of(node("s", NodeKind.START), wait, end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "e"),
            link("w", Ports.EXPIRED, "e")));
    RunDriver run = RunDriver.started(drawing);

    RunOpenStep open = RunOpenSteps
        .of(run.plan(), run.state(), EXPRESSIONS).get(0);

    assertEquals("pagamento-confirmado", open.eventName());
    assertEquals(RunStep.Waiting.MESSAGE, open.waiting());
    assertEquals(RunGraphs.hours(2), open.times().deadline());
  }

  @Test
  void theStepBuiltWithoutTheAssigneeHasNone() {
    RunOpenStep open = new RunOpenStep("token-1", "t", NodeKind.TASK, "t",
        List.of(), RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.COMPLETE, List.of(), false, List.of(), List.of(),
        Map.of(), "Financeiro", RunOpenStep.Times.NONE);

    assertNull(open.assignee());
    assertEquals("Financeiro", open.role());
  }

  @Test
  void computesTheValuesTheFieldsStartWith() {
    Node form = withFields(task("t"),
        RunGraphs.field("n", "number").withInitial("number"),
        RunGraphs.field("d", "date").withInitial("date"),
        RunGraphs.choice("c", "A", "B").withInitial("choice"),
        RunGraphs.field("b", "checkbox").withInitial("flag"),
        RunGraphs.field("t", "text").withInitial("text"),
        RunGraphs.field("x", "number").withInitial("text"),
        RunGraphs.field("y", "date").withInitial("text"),
        RunGraphs.field("z", "choice").withOptions(List.of("A"))
            .withInitial("flag"),
        RunGraphs.field("w", "checkbox").withInitial("text"),
        RunGraphs.field("v", "text").withInitial("blank"),
        RunGraphs.field("u", "text").withInitial("broken"),
        RunGraphs.field("plain", "text"));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("number", 1500.0).returning("date", "2026-12-08")
        .returning("choice", "B").returning("flag", true)
        .returning("text", " olá ").returning("blank", "  ")
        .failing("broken", "Não calcula.");
    RunDriver run = RunDriver.started(around(form), expressions);

    List<RunOpenStep> open = RunOpenSteps.of(run.plan(), run.state(),
        expressions);

    assertEquals(Map.of("n", "1500", "d", "2026-12-08", "c", "B", "b", true,
        "t", "olá"), open.get(0).initialValues());
  }

  @Test
  void computesTheListsTheFieldsStartWith() {
    Node form = withFields(task("t"),
        RunGraphs.list("n", "number").withInitial("numbers"),
        RunGraphs.list("d", "date").withInitial("dates"),
        RunGraphs.list("t", "text").withInitial("texts"),
        RunGraphs.list("e", "text").withInitial("empty"),
        RunGraphs.list("o", "date").withInitial("texts"),
        RunGraphs.list("m", "text").withInitial("mixed"),
        RunGraphs.list("l", "text").withInitial("long"),
        RunGraphs.list("s", "text").withInitial("single"),
        RunGraphs.list("b", "text").withInitial("blanks"),
        RunGraphs.list("i", "text").withInitial("nested"),
        RunGraphs.field("x", "text").withInitial("texts"));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("numbers", List.of(1500.0, 2.5))
        .returning("dates", List.of("2026-12-08"))
        .returning("texts", List.of(" a ", "b"))
        .returning("empty", List.of())
        .returning("mixed", List.of("a", true))
        .returning("long",
            Collections.nCopies(StepField.MAX_ITEMS + 1, "a"))
        .returning("single", "a").returning("blanks", List.of("a", " "))
        .returning("nested", List.of(List.of("a")));
    RunDriver run = RunDriver.started(around(form), expressions);

    List<RunOpenStep> open = RunOpenSteps.of(run.plan(), run.state(),
        expressions);

    assertEquals(Map.of("n", List.of("1500", "2.5"), "d",
        List.of("2026-12-08"), "t", List.of("a", "b")),
        open.get(0).initialValues());
  }

  @Test
  void aTokenOutsideTheProcessIsNotDescribed() {
    RunLevel plan = RunGraphs.plan(around(task("t")));
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-1", "t/x", RunToken.State.PENDING),
            new RunToken("token-2", "x", RunToken.State.PENDING)),
        3, List.of(), Map.of(), null, null);

    assertEquals(List.of(), RunOpenSteps.of(plan, state, EXPRESSIONS));
  }

  @Test
  void aFinishedRunHasNoOpenStep() {
    RunDriver run = RunDriver.started(around(task("t")))
        .apply(complete("t"));

    assertTrue(RunOpenSteps.of(run.plan(), run.state(), EXPRESSIONS)
        .isEmpty());
  }
}
