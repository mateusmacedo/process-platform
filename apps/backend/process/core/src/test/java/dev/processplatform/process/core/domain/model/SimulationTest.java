package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.choose;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.automatic;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.BoundaryGraphs;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Lane;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunStepStates;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.ScriptGraphs;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.SubscriptionGraphs;
import dev.processplatform.process.graph.domain.model.TestActivities;

class SimulationTest {

  private static final Simulation SIMULATION = new Simulation(
      new ScriptedExpressions());

  @Test
  void simulatesUntilTheFirstStepThatNeedsAPerson() {
    SimulationResult result = run(approvalFlow(), Map.of(), List.of());

    assertEquals(SimulationResult.Status.RUNNING, result.status());
    assertFalse(result.finished());
    RunOpenStep open = result.open().get(0);
    assertEquals("token-1", open.token());
    assertEquals("ok", open.step());
    assertEquals(RunStep.Resolution.CHOOSE, open.resolution());
    assertEquals(List.of(new RunOpenStep.Choice("approved", "Aprovado"),
        new RunOpenStep.Choice("rejected", "Rejeitado")), open.choices());
    assertEquals("Diretoria", open.role());
    assertEquals(RunGraphs.hours(8), open.times().dueIn());
    assertEquals(0, result.applied());
  }

  @Test
  void showsTheCandidatesWhoWouldReceiveTheTask() {
    Node shared = node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
        List.of(new Candidate("group", "g-1"),
            new Candidate("card-assignee", null)));

    RunOpenStep open = run(around(shared), Map.of(), List.of()).open().get(0);

    assertEquals(
        List.of(new StepCandidate(StepCandidate.Kind.GROUP, "g-1"),
            StepCandidate.CARD_ASSIGNEE),
        open.candidates().all());
  }

  @Test
  void showsWhatTheRunWouldAskAboutTheCandidatesAsStartedByWhoSimulates() {
    Node shared = node("h", NodeKind.HUMAN_TASK).with(NodeField.CANDIDATES,
        List.of(new Candidate("position", "Gestor", null,
            "execucao.iniciadaPor")));

    CandidateLookup manager = SIMULATION
        .run(around(shared), StartPoint.unchosen(), Map.of(), List.of(),
            PublishedGraphs.none(), Semantics.CURRENT, "p-1")
        .candidates().get("token-1").get(0);

    assertEquals(List.of("Gestor"), manager.values());
    assertEquals("p-1", manager.sameUnitAs());
    assertEquals(Map.of(),
        run(around(node("h", NodeKind.HUMAN_TASK)), Map.of(), List.of())
            .candidates());
  }

  @Test
  void replaysTheAnswersInOrderUntilTheEnd() {
    List<RunEvent> answers = List.of(
        new RunEvent.Choose("ok", "token-1", List.of("approved"), Map.of(),
            null),
        complete("pay"));

    SimulationResult result = SIMULATION.run(approvalFlow(), null, answers,
        PublishedGraphs.none(),
        Semantics.CURRENT);

    assertTrue(result.finished());
    assertEquals("Concluído", result.outcome().label());
    assertEquals(2, result.applied());
    assertEquals(List.of(), result.open());
    assertEquals(List.of(), result.issues());
    assertEquals(new RunEffect.ProcessFinished(RunStep.Outcome.COMPLETED),
        result.trail().get(result.trail().size() - 1));
  }

  @Test
  void fillsTheFieldsTheAnswerLeavesEmptyWithTheSampleData() {
    Node form = withFields(task("t"), RunGraphs.required("a", "text"),
        RunGraphs.required("b", "number"));
    Map<String, Map<String, Object>> input = Map.of("t",
        Map.of("a", "exemplo", "b", "10"));

    SimulationResult result = run(around(form), input,
        List.of(complete("t", Map.of("b", "20"))));

    assertEquals(Map.of("campo_a", "exemplo", "campo_b", 20.0),
        result.data().get("t").values());
  }

  @Test
  void theSampleDataFillsTheValuesOfEveryAnswerThatHasThem() {
    Node activity = withFields(node("a", NodeKind.AUTOMATED_TASK),
        RunGraphs.field("r", "text"));
    Node approval = withFields(node("ok", NodeKind.APPROVAL),
        RunGraphs.field("n", "text"));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), activity, approval,
            node("w", NodeKind.WAIT_EVENT), end("e")),
        List.of(link("s", "a"), link("a", "ok"),
            link("ok", Ports.APPROVED, "w"), link("w", Ports.RECEIVED, "e")));
    Map<String, Map<String, Object>> input = Map.of("a", Map.of("r", "R-1"),
        "ok", Map.of("n", "nota"), "w", Map.of("x", "1"), "e", Map.of());
    List<RunEvent> answers = List.of(
        new RunEvent.ActivityResult("a", null, Map.of()),
        choose("ok", Ports.APPROVED),
        new RunEvent.MessageReceived("w", null));

    SimulationResult result = run(drawing, input, answers);

    assertTrue(result.finished());
    assertEquals(Map.of("campo_r", "R-1"), result.data().get("a").values());
    assertEquals(Map.of("campo_n", "nota"), result.data().get("ok").values());
  }

  @Test
  void theDueInOfAHumanTaskExpiresByTheExpiredExit() {
    Node human = withFields(node("h", NodeKind.HUMAN_TASK),
        RunGraphs.required("nota", "text"))
        .with(NodeField.DUE_IN, RunGraphs.hours(4));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), human, task("late"), end("e")),
        List.of(link("s", "h"), link("h", "e"),
            link("h", Ports.EXPIRED, "late"), link("late", "e")));

    SimulationResult result = run(drawing, Map.of(),
        List.of(new RunEvent.DeadlineReached("h", null, null)));

    assertEquals(1, result.applied());
    assertEquals(List.of("late"),
        result.open().stream().map(RunOpenStep::step).toList());
    assertEquals("Prazo expirado", result.data().get("h").exit());
    assertTrue(result.takenExits().contains("h:expired"));
    assertTrue(result.trail().contains(new RunEffect.StepResolved("h", "h",
        RunEffect.ResolvedBy.DEADLINE,
        List.of(new RunEffect.ExitTaken(Ports.EXPIRED, "Prazo expirado",
            null)),
        List.of(), null)));
  }

  @Test
  void stopsAtTheFirstRefusedAnswerAndSaysWhichOne() {
    List<RunEvent> answers = List.of(choose("ok", "rejected"),
        complete("pay"));

    SimulationResult result = run(approvalFlow(), Map.of(), answers);

    assertEquals(0, result.applied());
    assertEquals(List.of(new SimulationResult.Issue("note-required", "ok",
        "ok", 0, "Informe o motivo da rejeição.")), result.issues());
    assertEquals(List.of("ok"),
        result.open().stream().map(RunOpenStep::step).toList());
  }

  @Test
  void reportsADrawingThatCannotStart() {
    SimulationResult result = SIMULATION.run(
        graph(List.of(task("t")), List.of()), null, List.of(),
        PublishedGraphs.none(),
        Semantics.CURRENT);

    assertEquals(SimulationResult.Status.NOT_STARTED, result.status());
    assertEquals(List.of(new SimulationResult.Issue("missing-start", null,
        null, null, "O processo não tem um bloco Início.")), result.issues());
    assertNull(result.outcome());
  }

  @Test
  void reportsTheRuleThatDidNotDecideAndTheDataThatWasNotComputed() {
    Node decision = automatic(gateway("d", NodeKind.DECISION,
        branch("a", "never"), branch("b", null)));
    Node payment = RunGraphs.subprocess("p", around(task("it")))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i", "valor", "etapas.x.valor")));
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), decision, payment, end("e")),
        List.of(link("s", "d"), link("d", "a", "p"), link("d", "b", "e"),
            link("p", "e")));
    Simulation simulation = new Simulation(
        new ScriptedExpressions().returning("never", false));

    SimulationResult result = simulation.run(drawing, Map.of(),
        List.of(choose("d", "a")), PublishedGraphs.none(),
        Semantics.CURRENT);

    assertEquals(List.of(
        new SimulationResult.Issue("rule-undecided", "d", "d", null,
            "d: Nenhuma condição foi atendida. A escolha ficou com uma "
                + "pessoa."),
        new SimulationResult.Issue("inputs-not-evaluated", "p", "p", null,
            "p: Entradas não calculadas. valor: O dado etapas.x.valor "
                + "não existe.")),
        result.issues());
  }

  @Test
  void theSameRequestGivesTheSameResult() {
    List<RunEvent> answers = List.of(choose("ok", "approved"));

    SimulationResult first = run(approvalFlow(), Map.of(), answers);
    SimulationResult second = run(approvalFlow(), Map.of(), answers);

    assertEquals(first, second);
  }

  @Test
  void showsTheStateOfEachStepForTheDiagram() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), RunGraphs.subprocess("sp", around(task("it"))),
            node("j", NodeKind.PARALLEL_JOIN), end("e"),
            node("lone", NodeKind.END)),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "sp"),
            link("ta", "j"), link("sp", "j"), link("j", "e")));

    SimulationResult result = run(drawing, Map.of(),
        List.of(complete("ta")));

    assertEquals(Map.of("s", RunStepStates.State.DONE, "p",
        RunStepStates.State.DONE, "ta", RunStepStates.State.DONE,
        "sp/s", RunStepStates.State.DONE, "sp", RunStepStates.State.ACTIVE,
        "sp/it", RunStepStates.State.ACTIVE, "j",
        RunStepStates.State.WAITING), result.states());
    assertTrue(result.takenExits().contains("ta:out"));
  }

  @Test
  void aStepClosedByAnExceptionIsDoneAndOneLeftOpenIsActive() {
    Node closing = RunGraphs.exception("x", "h");
    Node aside = RunGraphs.exception("y", "k").with(NodeField.INTERRUPTING,
        false);
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            node("h", NodeKind.HUMAN_TASK), node("k", NodeKind.HUMAN_TASK),
            closing, aside, task("tx"), task("ty")),
        List.of(link("s", "p"), link("p", "a", "h"), link("p", "b", "k"),
            link("x", "tx"), link("y", "ty")));

    SimulationResult result = run(drawing, Map.of(),
        List.of(RunDriver.raise("h", "x"), RunDriver.raise("k", "y")));

    assertEquals(RunStepStates.State.DONE, result.states().get("h"));
    assertEquals(RunStepStates.State.ACTIVE, result.states().get("k"));
    assertEquals(List.of("k", "tx", "ty"),
        result.open().stream().map(RunOpenStep::step).toList());
  }

  /** O aviso vence e a atividade segue; o prazo a encerra, uma vez só. */
  @Test
  void theClockOfABoundaryFiresAsTheExecutionFires() {
    Node reminder = EscalationGraphs
        .nonInterrupting(BoundaryGraphs.after("aviso", "t", "PT1H"));
    Graph drawing = ErrorGraphs.guarded(task("t"), reminder,
        BoundaryGraphs.after("prazo", "t", "PT2H"));

    RunOpenStep armed = run(drawing, Map.of(), List.of()).open().get(0);
    SimulationResult reminded = run(drawing, Map.of(),
        List.of(BoundaryGraphs.due("t", "aviso")));
    SimulationResult closed = run(drawing, Map.of(),
        List.of(BoundaryGraphs.due("t", "aviso"),
            BoundaryGraphs.due("t", "prazo"),
            BoundaryGraphs.due("t", "prazo")));

    assertEquals(List.of("aviso", "prazo"), armed.boundaryTimers().stream()
        .map(RunOpenStep.BoundaryTimer::exception).toList());
    assertEquals(List.of("t", "r-aviso"),
        reminded.open().stream().map(RunOpenStep::step).toList());
    assertEquals(List.of("r-aviso", "r-prazo"),
        closed.open().stream().map(RunOpenStep::step).toList());
    assertEquals(2, closed.applied());
    assertEquals("not-actionable", closed.issues().get(0).code());
  }

  @Test
  void theCycleOfABoundaryPassesOneOccurrenceAtATime() {
    Graph drawing = ErrorGraphs.guarded(task("t"), EscalationGraphs
        .nonInterrupting(BoundaryGraphs.every("aviso", "t", "R2/PT1H")));
    RunEvent due = BoundaryGraphs.due("t", "aviso");

    SimulationResult first = run(drawing, Map.of(), List.of(due));
    SimulationResult last = run(drawing, Map.of(), List.of(due, due, due));

    assertEquals(2, first.open().get(0).boundaryTimers().get(0).timer()
        .occurrence());
    assertEquals(List.of(), last.open().get(0).boundaryTimers());
    assertEquals(List.of("t", "r-aviso", "r-aviso"),
        last.open().stream().map(RunOpenStep::step).toList());
    assertEquals(2, last.applied());
    assertEquals("timer-not-armed", last.issues().get(0).code());
  }

  @Test
  void theTimeOfTheFlowIsShownAndFiresByTheDeadline() {
    Graph drawing = FlowEventGraphs.chain(
        FlowEventGraphs.cycling("w", NodeKind.TIMER, "R/P1D"), task("t"));

    RunOpenStep waiting = run(drawing, Map.of(), List.of()).open().get(0);
    SimulationResult due = run(drawing, Map.of(),
        List.of(new RunEvent.DeadlineReached("w", null, null)));

    assertEquals(RunStep.Waiting.TIME, waiting.waiting());
    assertEquals("R/P1D", waiting.times().timer().timeCycle());
    assertEquals(List.of("t"),
        due.open().stream().map(RunOpenStep::step).toList());
  }

  @Test
  void theTimeOfTheFlowThatIsNotCalculatedIsReportedOnTheStep() {
    Graph drawing = FlowEventGraphs.chain(FlowEventGraphs.lasting("w",
        NodeKind.WAIT_EVENT, "etapas.pedido.prazo"));

    SimulationResult result = run(drawing, Map.of(), List.of());

    assertEquals("timer-not-evaluated", result.issues().get(0).code());
    assertEquals("w", result.issues().get(0).step());
    assertEquals(RunStep.Waiting.PERSON, result.open().get(0).waiting());
  }

  @Test
  void aProcessWithEveryEventIsSimulatedToTheEnd() {
    SimulationResult result = run(FlowEventGraphs.everyEvent(), Map.of(),
        List.of(
            new RunEvent.MessageReceived("wm", null, MessageGraphs.CANCELLED,
                Map.of()),
            new RunEvent.DeadlineReached("wt", null, null),
            complete("aprovar")));

    assertTrue(result.finished());
    assertEquals(List.of(), result.issues());
    assertEquals(FlowEventGraphs.CANCELLED, result.outcome().label());
  }

  /** A etapa encerrada pelo término não conta como concluída. */
  @Test
  void theTerminationEndsTheSimulationAndSaysWhatItClosed() {
    Graph drawing = SignalGraphs.parallel(
        List.of(task("t"), FlowEventGraphs.terminating("x")),
        List.of(task("other")));

    SimulationResult result = run(drawing, Map.of(), List.of(complete("t")));

    assertTrue(result.finished());
    assertEquals(FlowEventGraphs.CANCELLED, result.outcome().label());
    assertTrue(result.trail().contains(new RunEffect.ScopeTerminated(null,
        "x", "x", List.of(), 1, 0, 0)));
    assertEquals(RunStepStates.State.DONE, result.states().get("t"));
    assertFalse(result.states().containsKey("other"));
  }

  @Test
  void describesTheTokensThatDoNotWaitForAPerson() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("ta"), RunGraphs.subprocess("sp", around(task("it"))),
            node("j", NodeKind.PARALLEL_JOIN), end("e")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "sp"),
            link("ta", "j"), link("sp", "j"), link("j", "e")));

    List<RunOpenStep> open = run(drawing, Map.of(), List.of(complete("ta")))
        .open();

    RunOpenStep scope = open.get(0);
    assertEquals(RunToken.State.SCOPE, scope.state());
    assertNull(scope.resolution());
    assertNull(scope.waiting());
    RunOpenStep inside = open.get(1);
    assertEquals(List.of("sp"), inside.within());
    assertEquals(RunStep.Resolution.COMPLETE, inside.resolution());
    assertEquals(List.of(), inside.choices());
    RunOpenStep waiting = open.get(2);
    assertEquals(RunToken.State.WAITING, waiting.state());
    assertEquals(RunOpenStep.Times.NONE, waiting.times());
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
    Simulation simulation = new Simulation(new ScriptedExpressions()
        .returning("number", 1500.0).returning("date", "2026-12-08")
        .returning("choice", "B").returning("flag", true)
        .returning("text", " olá ").returning("blank", "  ")
        .failing("broken", "Não calcula."));

    SimulationResult result = simulation.run(around(form), Map.of(),
        List.of(), PublishedGraphs.none(),
        Semantics.CURRENT);

    assertEquals(Map.of("n", "1500", "d", "2026-12-08", "c", "B", "b", true,
        "t", "olá"), result.open().get(0).initialValues());
  }

  @Test
  void asksTheResultOfTheActivityStepByTheOutputOfTheActivity() {
    Simulation simulation = new Simulation(new ScriptedExpressions(),
        TestActivities.catalog());

    SimulationResult result = simulation.run(around(request("a")), Map.of(),
        List.of(), PublishedGraphs.none(), Semantics.CURRENT);

    RunOpenStep open = result.open().get(0);
    assertEquals("a", open.step());
    assertEquals(HTTP_REQUEST.resultFields(), open.fields());
  }

  @Test
  void keepsTheSimulatedActivityResultByTheOutputNames() {
    Simulation simulation = new Simulation(new ScriptedExpressions(),
        TestActivities.catalog());
    Map<String, Map<String, Object>> input = Map.of("a",
        Map.of("body", "{}"));

    SimulationResult result = simulation.run(around(request("a")), input,
        List.of(new RunEvent.ActivityResult("a", null,
            Map.of("status", 201.0))),
        PublishedGraphs.none(), Semantics.CURRENT);

    assertTrue(result.finished());
    assertEquals(Map.of("status", 201.0, "body", "{}"),
        result.data().get("a").values());
  }

  @Test
  void asksTheResultOfTheGuidedActivityByTheOutputOfItsOperation() {
    Simulation simulation = new Simulation(new ScriptedExpressions(),
        ContractGraphs.catalog());
    Graph drawing = around(ContractGraphs.reserving("a"))
        .withDeclarations(ContractGraphs.declarations());

    SimulationResult waiting = simulation.run(drawing, Map.of(), List.of(),
        PublishedGraphs.none(), Semantics.CURRENT);
    SimulationResult answered = simulation.run(drawing, Map.of(),
        List.of(new RunEvent.ActivityResult("a", null,
            Map.of("reserva", "R-1"))),
        PublishedGraphs.none(), Semantics.CURRENT);

    assertEquals(List.of("reserva", "validade"), waiting.open().get(0)
        .fields().stream().map(StepField::key).toList());
    assertTrue(answered.finished());
    assertEquals(Map.of("reserva", "R-1"),
        answered.data().get("a").values());
  }

  @Test
  void waitsForTheAnswerOfTheOperationThatASendTaskCalls() {
    Simulation simulation = new Simulation(new ScriptedExpressions(),
        OperationGraphs.catalog());
    Graph drawing = MessageGraphs
        .sequence(OperationGraphs.calling("m", NodeKind.SEND_MESSAGE,
            OperationGraphs.LOOKUP))
        .withDeclarations(OperationGraphs.declarations());

    SimulationResult waiting = simulation.run(drawing, Map.of(), List.of(),
        PublishedGraphs.none(), Semantics.CURRENT);
    SimulationResult answered = simulation.run(drawing, Map.of(),
        List.of(new RunEvent.ActivityResult("m", null,
            Map.of("codigo", 7.0))),
        PublishedGraphs.none(), Semantics.CURRENT);

    assertEquals(OperationGraphs.ORDER_LOOKUP.resultFields(),
        waiting.open().get(0).fields());
    assertTrue(answered.finished());
    assertEquals(Map.of("codigo", 7.0),
        answered.data().get("m").values());
  }

  @Test
  void reportsTheActivityFailureThatNothingCatches() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            node("a", NodeKind.AUTOMATED_TASK), end("e")),
        List.of(link("s", "a"), link("a", "e")));

    SimulationResult result = run(drawing, Map.of(), List.of(
        new RunEvent.ActivityFailed("a", null, "timeout", Map.of())));

    assertEquals(SimulationResult.Status.RUNNING, result.status());
    assertEquals(List.of("error-unresolved"),
        result.issues().stream().map(SimulationResult.Issue::code).toList());
    assertEquals("a: nenhuma borda captura o erro timeout.",
        result.issues().get(0).message());
  }

  @Test
  void runsTheScriptAndReportsTheOneThatFails() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("{\"total\": 1}", Map.of("total", 90.0))
        .failing("{\"total\": 1/0}", "A expressão divide por zero.");
    StepField total = ScriptGraphs.result("total", ActivityField.Type.NUMBER);
    Graph graph = graph(
        List.of(node("s", NodeKind.START), ScriptGraphs.script("c", total),
            ScriptGraphs.script("d", "{\"total\": 1/0}", total), end("e")),
        List.of(link("s", "c"), link("c", "d"), link("d", "e")));

    SimulationResult result = new Simulation(expressions).run(graph, Map.of(),
        List.of(), PublishedGraphs.none(), Semantics.CURRENT);

    assertEquals(SimulationResult.Status.RUNNING, result.status());
    assertEquals(List.of("d: A expressão divide por zero."), result.issues()
        .stream().map(SimulationResult.Issue::message).toList());
    assertEquals(List.of("script-failed"), result.issues().stream()
        .map(SimulationResult.Issue::code).toList());
  }

  @Test
  void reportsTheEscalationThatNothingCatches() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START),
            EscalationGraphs.throwing("x", NodeKind.THROW_EVENT, "atraso"),
            end("e")),
        List.of(link("s", "x"), link("x", "e")))
        .withDeclarations(EscalationGraphs.declarations());

    SimulationResult result = run(drawing, Map.of(), List.of());

    assertTrue(result.finished());
    assertEquals(List.of("escalation-unresolved"),
        result.issues().stream().map(SimulationResult.Issue::code).toList());
    assertEquals("x: nenhuma borda captura a escalação Atraso.",
        result.issues().get(0).message());
  }

  @Test
  void reportsTheCycleThatPassesTheLimit() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), node("m1", NodeKind.MERGE),
            node("m2", NodeKind.MERGE)),
        List.of(link("s", "m1"), link("m1", "m2"), link("m2", "m1")));

    SimulationResult result = run(drawing, Map.of(), List.of());

    assertEquals(SimulationResult.Status.RUNNING, result.status());
    assertEquals(List.of("cycle-limit"),
        result.issues().stream().map(SimulationResult.Issue::code).toList());
    assertEquals("m1: o ciclo passou de 100 voltas e parou aqui.",
        result.issues().get(0).message());
  }

  @Test
  void deliversTheMessageByItsKeysAndShowsTheirValue() {
    Graph drawing = CorrelationGraphs.sequence(
        MessageGraphs.receiving("a", "pedido"),
        MessageGraphs.receiving("b", "pago"));

    SimulationResult refused = run(drawing, Map.of(), List.of(
        CorrelationGraphs.order("a", 7), CorrelationGraphs.payment("b", 8)));
    SimulationResult accepted = run(drawing, Map.of(), List.of(
        CorrelationGraphs.order("a", 7), CorrelationGraphs.payment("b", 7)));

    assertEquals(1, refused.applied());
    assertEquals(List.of(new SimulationResult.Issue("correlation-mismatch",
        "b", "b", 1, "Esta mensagem é de outra execução: o valor não é o "
            + "mesmo em Pedido.")),
        refused.issues());
    assertTrue(accepted.finished());
    assertEquals(
        List.of(new RunKeyValue(RunKeyOwner.RUN, "key-pedido",
            Map.of("prop-numero", 7.0), List.of())),
        accepted.correlations());
  }

  @Test
  void theKeyFollowsTheDataAndTheMissingValueIsAProblemOfTheWait() {
    Graph drawing = SubscriptionGraphs.sequence(
        MessageGraphs.receiving("a", "pago"), SubscriptionGraphs.asking(),
        MessageGraphs.receiving("b", "pago"));

    SimulationResult result = run(drawing, Map.of(),
        List.of(CorrelationGraphs.payment("a", 7),
            SubscriptionGraphs.answering("t", 8),
            CorrelationGraphs.payment("b", 7)));

    assertEquals(2, result.applied());
    assertEquals(
        List.of(
            new SimulationResult.Issue("correlation-not-evaluated", "a", "a",
                null, "a: Chave de correlação sem valor. A espera pela "
                    + "mensagem pedido.pago só recebe a que for endereçada a "
                    + "ela; falta o valor de: Número do pedido."),
            new SimulationResult.Issue("correlation-mismatch", "b", "b", 2,
                "Esta mensagem é de outra execução: o valor não é o mesmo em "
                    + "Pedido.")),
        result.issues());
    assertEquals(
        List.of(new RunKeyValue(RunKeyOwner.RUN, "key-pedido",
            Map.of("prop-numero", 8.0), List.of())),
        result.correlations());
  }

  @Test
  void simulatesTheMessageThatTheProcessAwaitsAndSends() {
    Graph drawing = MessageGraphs.sequence(
        MessageGraphs.receiving("r", "pedido", "pedido"),
        MessageGraphs.sending("m", "pedido", "numero",
            "etapas.pedido.numero"));

    SimulationResult result = run(drawing, Map.of(),
        List.of(new RunEvent.MessageReceived("r", null, MessageGraphs.ORDER,
            Map.of("numero", 7, "cliente", 5))));

    assertTrue(result.finished());
    assertTrue(result.trail().contains(new RunEffect.MessageSent("m", "m",
        MessageGraphs.ORDER, Map.of("numero", 7.0))));
    assertEquals(List.of(new SimulationResult.Issue("payload-not-captured",
        "r", "r", null, "r: a mensagem pedido.recebido chegou com valores "
            + "que não são do tipo dos campos: cliente.")),
        result.issues());
  }

  private static SimulationResult run(Graph drawing,
      Map<String, Map<String, Object>> input, List<RunEvent> answers) {
    return SIMULATION.run(drawing, input, answers, PublishedGraphs.none(),
        Semantics.CURRENT);
  }

  /** Aprovação da diretoria ({@code ok}), pagamento ({@code pay}) e o Fim. */
  private static Graph approvalFlow() {
    Node approval = node("ok", NodeKind.APPROVAL).inLane("dir")
        .with(NodeField.DUE_IN, RunGraphs.hours(8));
    return graph(
        List.of(node("s", NodeKind.START), approval, task("pay"), end("e")),
        List.of(link("s", "ok"), link("ok", Ports.APPROVED, "pay"),
            link("ok", Ports.REJECTED, "e"), link("pay", "e")))
        .withLanes(List.of(new Lane("dir", "Diretoria")));
  }
}
