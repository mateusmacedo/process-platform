package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.declaring;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.message;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

class InterpreterMessageEventsTest {

  private static final Map<String, Object> CARGO = Map.of("numero", 7,
      "cliente", "Ana");

  private static RunEvent received(String step, String message) {
    return new RunEvent.MessageReceived(step, null, message, CARGO);
  }

  private static boolean has(RunDriver run, Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  private static List<RunMessageWait> waits(RunDriver run) {
    return RunMessageWaits.of(run.plan(), run.state());
  }

  @Test
  void aReceiveTaskOpensAWaitForItsMessage() {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pedido"), task("next")));

    assertEquals(RunStep.Waiting.MESSAGE,
        run.effect(RunEffect.StepOpened.class).waiting());
    assertEquals(
        new RunEffect.MessageWaitOpened("r", "token-1", null, ORDER),
        run.effect(RunEffect.MessageWaitOpened.class));
    assertEquals(List.of(new RunMessageWait("r", "token-1", null, ORDER)),
        waits(run));
    assertEquals(List.of(), RunSubscriptions.of(run.plan(), run.state()));
  }

  @Test
  void aReceiveTaskGoesOnWithTheReceivedData() {
    RunDriver run = RunDriver.started(
        sequence(receiving("r", "pedido", "pedido"), task("next")));

    run.apply(received("r", ORDER));

    RunEffect.StepResolved resolved = run
        .effect(RunEffect.StepResolved.class);
    assertEquals(List.of("next"), run.refs());
    assertEquals(RunEffect.ResolvedBy.MESSAGE, resolved.by());
    assertEquals(List.of(), resolved.exits());
    assertEquals(Map.of("pedido.numero", 7.0, "pedido.cliente", "Ana"),
        run.values("r"));
    assertEquals(
        new RunEffect.MessageWaitClosed("r", "token-1", null, ORDER),
        run.effect(RunEffect.MessageWaitClosed.class));
    assertEquals(List.of(), waits(run));
  }

  @Test
  void aReceiveTaskWithoutAnOutputKeyLeavesThePayloadOut() {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pedido"), task("next")));

    run.apply(received("r", ORDER));

    assertEquals(List.of("next"), run.refs());
    assertFalse(run.state().data().containsKey("r"));
  }

  @Test
  void theNextStepsReadTheReceivedData() {
    RunDriver byTask = RunDriver
        .started(sequence(receiving("r", "pedido", "origem"),
            sending("m", "pedido", "numero", "etapas.origem.numero")));
    RunDriver byWait = RunDriver
        .started(sequence(capturing(waiting("w", "pedido"), "origem"),
            sending("m", "pedido", "numero", "etapas.origem.numero")));

    byTask.apply(received("r", ORDER));
    byWait.apply(received("w", ORDER));

    assertEquals(Map.of("numero", 7.0),
        byTask.effect(RunEffect.MessageSent.class).values());
    assertEquals(Map.of("numero", 7.0),
        byWait.effect(RunEffect.MessageSent.class).values());
  }

  @Test
  void aWaitGoesOnByTheReceivedExitAndKeepsItsName() {
    RunDriver run = RunDriver.started(
        sequence(capturing(waiting("w", "pedido"), "pedido"), task("next")));

    run.apply(received("w", ORDER));

    RunStepData kept = run.state().data().get("w");
    assertEquals(List.of("next"), run.refs());
    assertEquals(
        List.of(new RunEffect.ExitTaken(Ports.RECEIVED, "Evento recebido",
            null)),
        run.effect(RunEffect.StepResolved.class).exits());
    assertEquals("Evento recebido", kept.exit());
    assertEquals(Map.of("pedido.numero", 7.0, "pedido.cliente", "Ana"),
        kept.values());
  }

  @Test
  void aWaitWithoutAnOutputKeepsOnlyTheExit() {
    RunDriver run = RunDriver
        .started(sequence(waiting("w", "pedido"), task("next")));

    run.apply(received("w", ORDER));

    RunStepData kept = run.state().data().get("w");
    assertEquals("Evento recebido", kept.exit());
    assertEquals(Map.of(), kept.values());
  }

  @Test
  void anExpiredWaitClosesWithoutTheMessage() {
    Node wait = waiting("w", "pedido").with(NodeField.DEADLINE, hours(2));
    RunDriver run = RunDriver.started(graph(
        List.of(node("s", NodeKind.START), wait, task("late"), end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "e"),
            link("w", Ports.EXPIRED, "late"), link("late", "e")))
        .withDeclarations(MessageGraphs.declarations()));

    run.apply(new RunEvent.DeadlineReached("w", null, null));

    assertEquals(List.of("late"), run.refs());
    assertEquals(RunEffect.ResolvedBy.DEADLINE,
        run.effect(RunEffect.StepResolved.class).by());
    assertTrue(has(run, RunEffect.MessageWaitClosed.class));
  }

  @Test
  void refusesTheMessageTheActivationDoesNotAwait() {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pedido"), task("next")));

    assertEquals(RunRefusal.MESSAGE_NOT_AWAITED,
        run.refuse(received("r", CANCELLED)));
    assertEquals(RunRefusal.MESSAGE_NOT_AWAITED,
        run.refuse(new RunEvent.MessageReceived("r", null)));

    run.apply(received("r", ORDER));

    assertEquals(RunRefusal.MESSAGE_NOT_AWAITED,
        run.refuse(received("next", ORDER)));
    assertEquals(RunRefusal.UNKNOWN_TOKEN, run.refuse(
        new RunEvent.MessageReceived("r", "token-1", ORDER, CARGO)));
  }

  @Test
  void theDirectResolutionStillServesTheWaitWithoutAMessage() {
    RunDriver run = RunDriver.started(
        sequence(node("w", NodeKind.WAIT_EVENT), task("next")));

    assertEquals(RunRefusal.MESSAGE_NOT_AWAITED,
        run.refuse(received("w", ORDER)));

    run.apply(new RunEvent.MessageReceived("w", null));

    assertEquals(List.of("next"), run.refs());
  }

  @Test
  void theDirectResolutionDoesNotServeAWaitThatNamesItsMessage() {
    RunDriver run = RunDriver
        .started(sequence(waiting("w", "pedido"), task("next")));

    assertEquals(RunRefusal.MESSAGE_NOT_AWAITED,
        run.refuse(new RunEvent.MessageReceived("w", null)));
  }

  @Test
  void onlyTheAddressedActivationReceivesTheMessage() {
    RunDriver run = RunDriver
        .started(parallel(List.of(receiving("r1", "pedido"), task("n1")),
            List.of(receiving("r2", "pedido"), task("n2"))));

    run.apply(received("r2", ORDER));

    assertEquals(Set.of("r1", "n2"), Set.copyOf(run.refs()));
  }

  @Test
  void anInterruptingBoundaryLeavesTheActivityAndSaysWhatItCancelled() {
    RunDriver run = RunDriver.started(guarded(request("a"),
        capturing(catching("b", "a", "pedido"), "pedido")));

    assertEquals("b", run.effect(RunEffect.MessageWaitOpened.class)
        .exception());

    run.apply(received("a", ORDER));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(new RunEffect.MessageCaught("a", "token-1", "a", "b", "b",
        ORDER, true, List.of("token-1")),
        run.effect(RunEffect.MessageCaught.class));
    assertEquals(7.0, run.values("b").get("pedido.numero"));
    assertEquals("b", run.effect(RunEffect.MessageWaitClosed.class)
        .exception());
  }

  @Test
  void anInterruptedSubprocessListsOnlyTheActivitiesInProgress() {
    Graph inner = graph(
        List.of(node("is", NodeKind.START), split("p", "a", "b"),
            request("a1"), task("t1"), end("y")),
        List.of(link("is", "p"), link("p", "a", "a1"), link("p", "b", "t1"),
            link("a1", "y"), link("t1", "y")));
    RunDriver run = RunDriver.started(guarded(subprocess("sp", inner),
        catching("b", "sp", "cancelado")));
    String activity = run.state().tokens().stream()
        .filter(token -> token.ref().equals("sp/a1")).findFirst()
        .orElseThrow().id();

    run.apply(received("sp", CANCELLED));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(List.of(activity),
        run.effect(RunEffect.MessageCaught.class).cancelledActivities());
  }

  @Test
  void aNonInterruptingBoundaryKeepsTheActivityAndGoesOnWaiting() {
    RunDriver run = RunDriver.started(guarded(request("a"),
        catching("b", "a", "cancelado").with(NodeField.INTERRUPTING, false)));

    run.apply(received("a", CANCELLED));

    assertEquals(Set.of("a", "r-b"), Set.copyOf(run.refs()));
    assertEquals(List.of(),
        run.effect(RunEffect.MessageCaught.class).cancelledActivities());
    assertFalse(has(run, RunEffect.MessageWaitClosed.class));
    assertEquals(1, waits(run).size());
  }

  @Test
  void theMessageIsConsumedByTheFirstBoundaryThatAwaitsIt() {
    RunDriver run = RunDriver.started(guarded(task("t"),
        catching("other", "t", "pedido"), catching("first", "t", "cancelado"),
        catching("second", "t", "cancelado")));

    run.apply(received("t", CANCELLED));

    assertEquals(List.of("r-first"), run.refs());
  }

  @Test
  void aBoundaryThatAwaitsAMessageIsNotRaisedByHand() {
    RunDriver run = RunDriver
        .started(guarded(task("t"), catching("b", "t", "cancelado")));

    assertEquals(RunRefusal.OCCURRENCE_ONLY, run.refuse(raise("t", "b")));
  }

  @Test
  void aValueThatDoesNotFitTheStructureStaysOutAndIsReported() {
    Map<String, Object> wrong = Map.of("numero", "sete", "cliente", "Ana");
    RunDriver byTask = RunDriver.started(
        sequence(receiving("r", "pedido", "pedido"), task("next")));
    RunDriver byBoundary = RunDriver.started(guarded(task("t"),
        capturing(catching("b", "t", "pedido"), "pedido")));

    byTask.apply(new RunEvent.MessageReceived("r", null, ORDER, wrong));
    byBoundary.apply(new RunEvent.MessageReceived("t", null, ORDER, wrong));

    assertEquals(List.of("next"), byTask.refs());
    assertEquals(Map.of("pedido.cliente", "Ana"), byTask.values("r"));
    assertEquals(new RunEffect.MessageMismatched("r", "r", ORDER,
        List.of("numero")), byTask.effect(RunEffect.MessageMismatched.class));
    assertEquals(new RunEffect.MessageMismatched("t", "t", ORDER,
        List.of("numero")),
        byBoundary.effect(RunEffect.MessageMismatched.class));
  }

  @Test
  void theSendTaskSendsTheMessageAndCompletes() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("'7'", 7);
    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "numero", "'7'"), task("next")),
        expressions);

    assertEquals(
        new RunEffect.MessageSent("m", "m", ORDER, Map.of("numero", 7.0)),
        run.effect(RunEffect.MessageSent.class));
    assertEquals(List.of("next"), run.refs());
  }

  @Test
  void theEventsSendTheirMessageAndThePathGoesOn() {
    Node thrower = throwing("x", NodeKind.THROW_EVENT, "pedido").with(
        NodeField.EVENT_INPUTS, List.of(new EventInput("def-x",
            List.of(new DataMapping("m1", "cliente", "'Ana'")))));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("'Ana'", "Ana");

    RunDriver between = RunDriver.started(sequence(thrower, task("next")),
        expressions);
    RunDriver atTheEnd = RunDriver
        .started(sequence(throwing("x", NodeKind.END, "cancelado")));

    assertEquals(Map.of("cliente", "Ana"),
        between.effect(RunEffect.MessageSent.class).values());
    assertEquals(List.of("next"), between.refs());
    assertEquals(new RunEffect.MessageSent("x", "x", CANCELLED, Map.of()),
        atTheEnd.effect(RunEffect.MessageSent.class));
    assertEquals(RunState.Status.COMPLETED, atTheEnd.state().status());
  }

  @Test
  void theRunDoesNotReceiveTheMessageItSends() {
    RunDriver run = RunDriver
        .started(parallel(List.of(sending("m", "cancelado"), task("n1")),
            List.of(receiving("r", "cancelado"), task("n2"))));

    assertEquals(Set.of("n1", "r"), Set.copyOf(run.refs()));
  }

  @Test
  void aValueThatCannotBeComputedIsAProblemAndTheMessageStillGoes() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .failing("x", "Sem x.");
    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "numero", "x"), task("next")),
        expressions);

    assertEquals(RunPayloads.PAYLOAD_NOT_EVALUATED,
        run.effect(RunEffect.NodeProblem.class).code());
    assertEquals(Map.of(),
        run.effect(RunEffect.MessageSent.class).values());
  }

  @Test
  void anUndeclaredOrUnnamedMessageIsNeitherSentNorAwaited() {
    Graph drawn = parallel(
        List.of(throwing("x", NodeKind.THROW_EVENT, "nada"), task("n1")),
        List.of(waiting("w", null)), List.of(receiving("r1", "vazia")),
        List.of(receiving("r2", " ")))
        .withDeclarations(declaring(List.of(), message("vazia", " ", null)));

    RunDriver run = RunDriver.started(drawn);

    assertFalse(has(run, RunEffect.MessageSent.class));
    assertEquals(List.of(), waits(run));
    assertEquals(Set.of("n1", "w", "r1", "r2"), Set.copyOf(run.refs()));
  }

  @Test
  void anEarlierSemanticsNeitherSendsNorWaits() {
    Graph drawn = parallel(
        List.of(throwing("x", NodeKind.THROW_EVENT, "pedido"), task("n1")),
        List.of(waiting("w", "pedido")), List.of(request("a"), task("n2")));
    Graph guarded = SignalGraphs
        .withBoundary(drawn, catching("b", "a", "pedido"))
        .withDeclarations(MessageGraphs.declarations());

    RunDriver run = RunDriver.started(
        RunLevel.of(guarded, PublishedGraphs.none(), new Semantics(3)));

    assertFalse(has(run, RunEffect.MessageSent.class));
    assertFalse(has(run, RunEffect.MessageWaitOpened.class));
    assertEquals(List.of(), waits(run));
  }

  @Test
  void theOutputKeyReservesAndOffersTheFieldsOfTheMessage() {
    Graph drawn = sequence(receiving("r", "pedido", "pedido"),
        node("pedido", NodeKind.TASK), sending("m", "cancelado"),
        receiving("sem", "cancelado", "aviso"),
        receiving("nada", "inexistente", "Não serve"));

    List<OfferedStep> offered = OfferedStep.of(drawn, Semantics.CURRENT,
        ActivityTypes.none());

    assertEquals(
        new OfferedStep("r", "pedido", "r", List.of("numero", "cliente"),
            MessageGraphs.declarations().item("item-pedido").orElseThrow()
                .fields()),
        offered.get(0));
    assertEquals("pedido_2", offered.get(1).key());
    assertEquals(List.of(), offered.get(2).data());
    assertEquals(new OfferedStep("sem", "aviso", "sem", List.of()),
        offered.get(3));
    assertEquals(4, offered.size());
  }

  @Test
  void aSendTaskWithAMessageRunsNoActivity() {
    Node both = TestActivities.block("m", NodeKind.SEND_MESSAGE,
        TestActivities.EMAIL_SEND, "c").with(NodeField.MESSAGE_REF, "pedido");

    assertFalse(ActivityBlocks.runsActivity(both, Semantics.CURRENT));
    assertTrue(ActivityBlocks.runsActivity(both, new Semantics(3)));
    assertEquals(List.of(), ActivityRules.of(sequence(sending("m", "pedido")),
        TestActivities.catalog()));
  }

  @Test
  void aResumedReceiveTaskAwaitsItsMessageAgain() {
    RunLevel plan = RunGraphs.plan(sequence(receiving("r", "pedido")));
    ResumeEntry entry = new ResumeEntry("r", "token-1", 2, List.of(),
        Map.of(), Map.of(), null, null, null);

    RunDriver resumed = RunDriver.resumed(plan, entry);
    InterpreterResult earlier = new Interpreter(new ScriptedExpressions())
        .resume(new RunLevel(plan.startId(), plan.steps(), new Semantics(3)),
            entry);

    assertEquals("token-1", resumed.effect(RunEffect.MessageWaitOpened.class)
        .token());
    assertEquals(new InterpreterResult.Refused(RunRefusal.RESUME_SEMANTICS),
        earlier);
  }
}
