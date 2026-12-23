package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.timeout;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class RunCompilerTest {

  @Test
  void keepsOnlyTheFieldsThatCanBeFilled() {
    Node form = RunGraphs.withFields(task("t"),
        StepField.of("a", " Nome ", "text"), StepField.of("b", " ", "text"),
        StepField.of(" ", "Sem id", "text"), StepField.of("c", "Cor", "color"),
        RunGraphs.choice("d", " ", "  "),
        RunGraphs.choice("e", " Sim ", "Sim", "Não").withInitial(" x "),
        StepField.of("a", "Repetido", "text"),
        new StepField("f", "Lista", StepField.CHOICE, false, null, null,
            null));

    List<StepField> fields = step(around(form), "t").fields();

    assertEquals(List.of("a", "e"),
        fields.stream().map(StepField::id).toList());
    assertEquals("Nome", fields.get(0).label());
    assertEquals(List.of("Sim", "Não"), fields.get(1).options());
    assertEquals("x", fields.get(1).initial());
  }

  @Test
  void carriesTheRuleThatShowsAFieldWithoutTheSpacesAround() {
    Node form = RunGraphs.withFields(task("t"),
        StepField.of("a", "Nome", "text")
            .withVisibleWhen(" formulario.tipo == \"PJ\" "),
        StepField.of("b", "Setor", "text").withVisibleWhen("  "));

    List<StepField> fields = step(around(form), "t").fields();

    assertEquals("formulario.tipo == \"PJ\"", fields.get(0).visibleWhen());
    assertNull(fields.get(1).visibleWhen());
  }

  @Test
  void keepsTheListsWithAKnownItemType() {
    Node form = RunGraphs.withFields(task("t"), RunGraphs.list("a", "number"),
        RunGraphs.list("b", "color"), RunGraphs.field("c", StepField.LIST),
        StepField.of("d", "Nome", "text").withItemType("number"));

    List<StepField> fields = step(around(form), "t").fields();

    assertEquals(List.of("a", "d"),
        fields.stream().map(StepField::id).toList());
    assertEquals("number", fields.get(0).itemType());
    assertNull(fields.get(1).itemType());
  }

  @Test
  void givesEachFieldTheKeyTheExpressionsRead() {
    Node form = RunGraphs.withFields(task("t"),
        StepField.of("a", "Valor", "number").withKey("total"),
        StepField.of("b", "Valor", "number"),
        StepField.of("c", "Saída", "text"),
        StepField.of("d", "Outro", "text").withKey("not a key"));

    List<StepField> fields = step(around(form), "t").fields();

    assertEquals(List.of("total", "valor", "saida_2", "outro"),
        fields.stream().map(StepField::key).toList());
  }

  @Test
  void keepsTheSubprocessMappingsWithAValidKeyAndAnExpression() {
    Node payment = RunGraphs.subprocess("p", around(task("t")))
        .with(NodeField.DATA_INPUTS, List.of(
            new DataMapping("1", " valor ", " etapas.a.b "),
            new DataMapping("2", "valor", "outra"),
            new DataMapping("3", "Valor", "x"),
            new DataMapping("4", "vazio", "  ")));

    RunStep step = step(around(payment), "p");

    assertEquals(List.of(new RunStep.Mapping("valor", "etapas.a.b")),
        step.dataInputs());
    assertEquals(List.of(), step.dataOutputs());
  }

  @Test
  void theRoleIsTheOneOfTheNodeOrTheNameOfTheLane() {
    Node withRole = node("a", NodeKind.HUMAN_TASK)
        .with(NodeField.ROLE, " Financeiro ").inLane("l1");
    Node inLane = node("b", NodeKind.HUMAN_TASK).inLane("l1");
    Node elsewhere = node("c", NodeKind.HUMAN_TASK).inLane("gone");
    Graph drawing = graph(List.of(node("s", NodeKind.START), withRole, inLane,
        elsewhere), List.of())
        .withLanes(List.of(new Lane("l1", " Compras ")));

    assertEquals("Financeiro", step(drawing, "a").role());
    assertEquals("Compras", step(drawing, "b").role());
    assertNull(step(drawing, "c").role());
  }

  @Test
  void theExceptionsAttachedToTheStepBecomeItsBoundaries() {
    Node guarded = node("h", NodeKind.HUMAN_TASK);
    Node aside = exception("x", "h").with(NodeField.INTERRUPTING, false)
        .with(NodeField.EXCEPTION_TRIGGER, "error");
    Node late = timeout("y", "h", hours(1));
    Node broken = exception("z", "h").with(NodeField.EXCEPTION_TRIGGER,
        "timeout");
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), guarded, aside, late, broken,
            exception("w", "other"), task("next")),
        List.of(link("s", "h"), link("x", "next"), link("y", "x")));

    List<RunStep.Boundary> boundaries = step(drawing, "h").boundaries();

    assertEquals(List.of(
        new RunStep.Boundary("x", "x", "error", false, null, "next"),
        new RunStep.Boundary("y", "y", "timeout", true, hours(1), null),
        new RunStep.Boundary("z", "z", "timeout", true, null, null)),
        boundaries);
    assertFalse(plan(drawing).step("x").isPresent());
  }

  @Test
  void readsTheTimesOfTheStep() {
    Node byDuration = node("a", NodeKind.TIMER).with(NodeField.DURATION,
        hours(3));
    Node byDate = node("b", NodeKind.TIMER).with(NodeField.TIMER_MODE, "until")
        .with(NodeField.UNTIL, "2026-12-31T18:00");
    Node badDate = node("c", NodeKind.TIMER).with(NodeField.TIMER_MODE,
        "until").with(NodeField.UNTIL, "amanhã");
    Node withOffset = node("o", NodeKind.TIMER)
        .with(NodeField.TIMER_MODE, "until")
        .with(NodeField.UNTIL, "2026-12-31T18:00-03:00");
    Node attended = node("d", NodeKind.APPROVAL).with(NodeField.DUE_IN,
        hours(4));
    Graph drawing = graph(List.of(node("s", NodeKind.START), byDuration,
        byDate, badDate, withOffset, attended), List.of());

    assertEquals(hours(3), step(drawing, "a").duration());
    assertNull(step(drawing, "a").until());
    assertEquals("2026-12-31T18:00", step(drawing, "b").until());
    assertNull(step(drawing, "b").duration());
    assertNull(step(drawing, "c").until());
    assertEquals("2026-12-31T18:00-03:00", step(drawing, "o").until());
    assertEquals(hours(4), step(drawing, "d").dueIn());
    assertNull(step(drawing, "a").dueIn());
    assertNull(step(drawing, "a").deadline());
  }

  @Test
  void readsTheValidAssigneeOfTheAttendedSteps() {
    Node byRole = node("a", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee("role", "r-1"));
    Node byCard = node("b", NodeKind.APPROVAL).with(NodeField.ASSIGNEE,
        new Assignee("card-assignee", null));
    Node broken = node("c", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee("person", " "));
    Node notAttended = task("d").with(NodeField.ASSIGNEE,
        new Assignee("person", "p-1"));
    Graph drawing = graph(List.of(node("s", NodeKind.START), byRole, byCard,
        broken, notAttended, node("e", NodeKind.HUMAN_TASK)), List.of());

    assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "r-1"),
        step(drawing, "a").assignee());
    assertSame(StepAssignee.CARD_ASSIGNEE, step(drawing, "b").assignee());
    assertNull(step(drawing, "c").assignee());
    assertNull(step(drawing, "d").assignee());
    assertNull(step(drawing, "e").assignee());
  }

  @Test
  void tellsWhichStepsExpireByTheirDeadline() {
    Node attended = node("a", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        hours(2));
    Node badDueIn = node("b", NodeKind.APPROVAL).with(NodeField.DUE_IN,
        new Duration(0, "hours"));
    Node waiting = node("w", NodeKind.WAIT_EVENT).with(NodeField.DEADLINE,
        hours(1));
    Graph drawing = graph(List.of(node("s", NodeKind.START), attended,
        badDueIn, waiting, task("t")), List.of());

    assertTrue(step(drawing, "a").expiresByDeadline());
    assertFalse(step(drawing, "b").expiresByDeadline());
    assertTrue(step(drawing, "w").expiresByDeadline());
    assertFalse(step(drawing, "t").expiresByDeadline());
  }

  @Test
  void tellsTheEventThatTheWaitAwaits() {
    Node named = node("w", NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME,
        "  pagamento-confirmado ");
    Node unnamed = node("u", NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME,
        "   ");
    Node other = node("t", NodeKind.TASK).with(NodeField.EVENT_NAME,
        "pagamento-confirmado");
    Graph drawing = graph(List.of(node("s", NodeKind.START), named, unnamed,
        other), List.of());

    assertEquals("pagamento-confirmado", step(drawing, "w").eventName());
    assertNull(step(drawing, "u").eventName());
    assertNull(step(drawing, "t").eventName());
  }

  @Test
  void tellsWhatEachKindWaitsFor() {
    Graph drawing = graph(Arrays.asList(node("s", NodeKind.START),
        node("a", NodeKind.APPROVAL), node("m", NodeKind.MERGE),
        node("p", NodeKind.SUBPROCESS), node("x", NodeKind.SEND_MESSAGE)),
        List.of());

    assertEquals(RunStep.Waiting.PERSON, step(drawing, "a").waiting());
    assertNull(step(drawing, "m").waiting());
    assertEquals(RunStep.Waiting.PERSON, step(drawing, "p").waiting());
    assertEquals(RunStep.Waiting.ACTIVITY, step(drawing, "x").waiting());
    assertTrue(step(drawing, "x").isActivity());
    assertEquals("m", step(drawing, "m").dataKey());
    assertEquals("a", step(drawing, "a").dataKey());
  }

  @Test
  void aDrawingWithoutStartHasNothingToRun() {
    assertEquals(RunLevel.empty(Semantics.CURRENT),
        plan(graph(List.of(task("t")), List.of())));
  }

  @Test
  void theCanvasOfASubprocessRunsInTheSemanticsOfTheLevelOutside() {
    Graph drawing = around(RunGraphs.subprocess("p", around(task("t"))));

    RunLevel plan = RunLevel.of(drawing, PublishedGraphs.none(),
        Semantics.FIRST);

    assertEquals(Semantics.FIRST, plan.semantics());
    assertEquals(Semantics.FIRST, plan.step("p").orElseThrow().inner()
        .semantics());
  }

  @Test
  void anExitWithoutLabelIsNamedByWhatItMeans() {
    RunStep.Exit next = new RunStep.Exit("out", PortMeaning.NEXT, null, null,
        null);
    RunStep.Exit branch = new RunStep.Exit("b", PortMeaning.PARALLEL, null,
        null, null);

    assertEquals("Seguir", next.name());
    assertEquals("Ramo", branch.name());
    assertEquals("Limite atingido", new RunStep.Exit("exhausted",
        PortMeaning.EXHAUSTED, null, null, null).name());
  }

  @Test
  void aForEachLeavesOutTheListFieldsOfItsResult() {
    Node each = RunGraphs.withFields(node("fe", NodeKind.FOR_EACH),
        RunGraphs.field("nota", "number"), RunGraphs.list("tags", "text"));
    Node form = RunGraphs.withFields(task("t"),
        RunGraphs.list("tags", "text"));

    assertEquals(List.of("nota"), step(around(each), "fe").fields().stream()
        .map(StepField::id).toList());
    assertEquals(List.of("tags"), step(around(form), "t").fields().stream()
        .map(StepField::id).toList());
  }

  @Test
  void findsTheLoopsInsideTheCycleOfEachLoop() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.loop("o", 2), task("a"),
            RunGraphs.loop("i", 2), task("b"), choice("db"), choice("da"),
            end("e"), RunGraphs.loop("solto", 1), RunGraphs.loop("fora", 1)),
        List.of(link("s", "o"), link("o", Ports.NEXT, "a"), link("a", "i"),
            link("i", Ports.NEXT, "b"), link("b", "db"),
            link("db", "again", "i"), link("db", "done", "da"),
            link("da", "again", "o"), link("da", "done", "solto"),
            link("solto", Ports.NEXT, "e"), link("fora", Ports.NEXT, "o")));

    assertEquals(List.of("i"), step(drawing, "o").innerLoops());
    assertEquals(List.of(), step(drawing, "i").innerLoops());
    assertEquals(List.of(), step(drawing, "solto").innerLoops());
    assertEquals(List.of(), step(drawing, "fora").innerLoops());
    assertEquals(2, step(drawing, "o").maxPasses());
  }

  @Test
  void ofTwoLoopsInTheSameCycleOnlyTheFirstContainsTheOther() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.loop("x", 2),
            RunGraphs.loop("y", 2), task("t"), choice("d"), end("e"),
            RunGraphs.loop("self", 2)),
        List.of(link("s", "x"), link("x", Ports.NEXT, "y"),
            link("y", Ports.NEXT, "t"), link("t", "d"),
            link("d", "again", "x"), link("d", "done", "self"),
            link("self", Ports.NEXT, "self"),
            link("self", Ports.EXHAUSTED, "e")));

    assertEquals(List.of("y"), step(drawing, "x").innerLoops());
    assertEquals(List.of(), step(drawing, "y").innerLoops());
    assertEquals(List.of(), step(drawing, "self").innerLoops());
    assertNull(step(drawing, "x").exit("out"));
  }

  private static Node choice(String id) {
    return RunGraphs.gateway(id, NodeKind.DECISION,
        RunGraphs.branch("again", null), RunGraphs.branch("done", null));
  }

  private static RunStep step(Graph drawing, String id) {
    return plan(drawing).step(id).orElseThrow();
  }
}
