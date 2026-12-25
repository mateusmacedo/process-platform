package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.SignalDeliveries.THROWER;
import static dev.processplatform.process.graph.domain.model.SignalDeliveries.assertSameDelivery;
import static dev.processplatform.process.graph.domain.model.SignalDeliveries.captures;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.CLOSED;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.awaiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.withBoundary;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.wrapping;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class InterpreterSignalEventsTest {

  private static final Map<String, Object> NOTICE = Map.of("motivo", "prazo");

  private static RunEvent received(String step, String signal) {
    return new RunEvent.SignalReceived(step, null, signal, NOTICE);
  }

  private static RunSignal notice() {
    return new RunSignal(STOP, NOTICE);
  }

  private static Node stoppable() {
    return RunGraphs.task("t");
  }

  private static boolean has(RunDriver run, Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  @Test
  void aWaitSubscribesAndGoesOnWithTheCapturedData() {
    RunDriver run = RunDriver
        .started(awaiting(capturing(waiting("w", "parada"), "aviso")));

    assertEquals(STOP,
        run.effect(RunEffect.SubscriptionOpened.class).signalName());
    assertEquals(List.of("w"),
        RunSubscriptions.of(run.plan(), run.state()).stream()
            .map(RunSubscription::step).toList());

    run.apply(received("w", STOP));

    assertEquals(List.of("next"), run.refs());
    assertEquals(Map.of("aviso.motivo", "prazo"), run.values("w"));
    assertEquals(RunEffect.ResolvedBy.SIGNAL,
        run.effect(RunEffect.StepResolved.class).by());
    assertEquals(STOP,
        run.effect(RunEffect.SubscriptionClosed.class).signalName());
  }

  @Test
  void aWaitForAnySignalTakesEveryName() {
    RunDriver run = RunDriver.started(awaiting(waiting("w", null)));

    run.apply(received("w", "outro"));

    assertEquals(List.of("next"), run.refs());
  }

  @Test
  void aSignalNobodyListensToIsRefused() {
    RunDriver run = RunDriver.started(awaiting(waiting("w", "parada")));

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(received("w", CLOSED)));
  }

  @Test
  void theTargetedMessageStillResolvesASignalWait() {
    RunDriver run = RunDriver.started(awaiting(waiting("w", "parada")));

    run.apply(new RunEvent.MessageReceived("w", null));

    assertEquals(List.of("next"), run.refs());
  }

  @Test
  void anInterruptingBoundaryLeavesTheActivity() {
    RunDriver run = RunDriver.started(guarded(stoppable(),
        capturing(catching("b", "t", "parada"), "aviso")));

    run.apply(received("t", STOP));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(Map.of("aviso.motivo", "prazo"), run.values("b"));
    assertEquals(true,
        run.effect(RunEffect.SignalCaught.class).interrupting());
  }

  @Test
  void aNonInterruptingBoundaryKeepsTheActivity() {
    RunDriver run = RunDriver.started(guarded(stoppable(),
        catching("b", "t", "parada").with(NodeField.INTERRUPTING, false)));

    run.apply(received("t", STOP));

    assertEquals(Set.of("t", "r-b"), Set.copyOf(run.refs()));
    assertFalse(has(run, RunEffect.SubscriptionClosed.class));
  }

  @Test
  void theNamedBoundaryInterruptsBeforeTheOneForAnySignal() {
    RunDriver run = RunDriver.started(guarded(stoppable(),
        catching("any", "t", null), catching("named", "t", "parada")));

    run.apply(received("t", STOP));

    assertEquals(List.of("r-named"), run.refs());
  }

  @Test
  void theOuterActivityIsInterruptedBeforeTheInnerOne() {
    Node inner = waiting("w", "parada");
    RunDriver run = RunDriver.started(withBoundary(
        parallel(List.of(RunGraphs.task("t1"),
            throwing("x", NodeKind.END, "parada")),
            List.of(wrapping("sp", inner))),
        catching("b", "sp", "parada")));

    run.apply(complete("t1"));

    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theThrowCarriesTheMappedValues() {
    Node thrower = throwing("x", NodeKind.THROW_EVENT, "parada").with(
        NodeField.EVENT_INPUTS, List.of(new EventInput("def-x",
            List.of(new DataMapping("m", "motivo", "'sem prazo'")))));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("'sem prazo'", "sem prazo");

    RunDriver run = RunDriver.started(guarded(thrower), expressions);

    RunEffect.SignalThrown thrown = run.effect(RunEffect.SignalThrown.class);

    assertEquals("x", thrown.step());
    assertEquals(STOP, thrown.signalName());
    assertEquals(Map.of("motivo", "sem prazo"), thrown.values());
    assertEquals(List.of("after"), run.refs());
  }

  @Test
  void anEarlierSemanticsNeitherThrowsNorListens() {
    RunDriver run = RunDriver.started(RunLevel.of(
        awaiting(waiting("w", "parada")), PublishedGraphs.none(),
        new Semantics(3)));

    assertFalse(has(run, RunEffect.SubscriptionOpened.class));
    assertEquals(List.of(), RunSubscriptions.of(run.plan(), run.state()));
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(received("w", STOP)));
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(notice()));
  }

  @Test
  void theBoundaryOfAForEachListensOnceForAllItsItems() {
    Node order = RunGraphs.withFields(RunGraphs.task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0);
    Graph drawn = withBoundary(graph(
        List.of(node("s", NodeKind.START), order, each, end("e")),
        List.of(link("s", "pedido"), link("pedido", "fe"), link("fe", "e"))),
        catching("b", "fe", "parada"));
    RunDriver run = RunDriver.started(drawn)
        .apply(complete("pedido", Map.of("itens", List.of("a", "b"))));

    assertEquals(1,
        RunSubscriptions.of(run.plan(), run.state()).size());

    run.apply(received("fe", STOP));

    assertEquals(List.of("r-b"), run.refs());
  }

  @Test
  void theOuterBoundaryWinsOverTheInnerWaitWhateverTheOrigin() {
    Graph drawn = withBoundary(
        parallel(THROWER, List.of(wrapping("sp", waiting("w", "parada")))),
        catching("b", "sp", "parada"));

    RunDriver receiver = assertSameDelivery(drawn, List.of("r-b"));

    assertFalse(has(receiver, RunEffect.StepResolved.class));
  }

  @Test
  void theAnswerAtOneWaitIsDeliveredToTheWholeRunByTheSameRule() {
    Graph drawn = withBoundary(
        parallel(THROWER, List.of(wrapping("sp", waiting("w", "parada")))),
        catching("b", "sp", "parada"));
    RunDriver byRun = RunDriver.started(drawn).receive(notice());
    RunDriver byStep = RunDriver.started(drawn);
    String innerWait = byStep.refs().stream()
        .filter(ref -> ref.endsWith("w")).findFirst().orElseThrow();

    byStep.apply(received(innerWait, STOP));

    assertEquals(byRun.refs(), byStep.refs());
    assertEquals(captures(byRun), captures(byStep));
    assertFalse(has(byStep, RunEffect.StepResolved.class));
  }

  @Test
  void theInnerNonInterruptingBoundaryCatchesBeforeTheOuterOneInterrupts() {
    Node inner = RunGraphs.subprocess("sp", guarded(stoppable(),
        catching("in", "t", "parada").with(NodeField.INTERRUPTING, false)));
    Graph drawn = withBoundary(parallel(THROWER, List.of(inner)),
        catching("b", "sp", "parada"));

    RunDriver receiver = assertSameDelivery(drawn, List.of("r-b"));

    assertEquals(List.of("in", "b"),
        captures(receiver).stream().map(RunEffect.SignalCaught.class::cast)
            .map(RunEffect.SignalCaught::exception).toList());
  }

  @Test
  void theWaitsOfParallelPathsAllReceiveWhateverTheOrigin() {
    Graph drawn = parallel(THROWER,
        List.of(waiting("w1", "parada"), RunGraphs.task("n1")),
        List.of(waiting("w2", null), RunGraphs.task("n2")));

    assertSameDelivery(drawn, List.of("n1", "n2"));
  }

  @Test
  void theWaitThatTheDeliveryOpensDoesNotTakeTheSameSignal() {
    Graph drawn = parallel(THROWER, List.of(waiting("w1", "parada"),
        waiting("w2", "parada"), RunGraphs.task("n")));

    assertSameDelivery(drawn, List.of("w2"));
  }

  @Test
  void theSignalFromOutsideCarriesItsValuesToEveryCapture() {
    RunDriver run = RunDriver.started(parallel(
        List.of(capturing(waiting("w1", "parada"), "um"),
            RunGraphs.task("n1")),
        List.of(capturing(waiting("w2", "parada"), "dois"),
            RunGraphs.task("n2"))));

    run.receive(notice());

    assertEquals(Map.of("um.motivo", "prazo"), run.values("w1"));
    assertEquals(Map.of("dois.motivo", "prazo"), run.values("w2"));
  }

  private static Node echoing(String expression) {
    return throwing("x", NodeKind.END, "parada").with(NodeField.EVENT_INPUTS,
        List.of(new EventInput("def-x",
            List.of(new DataMapping("m", "motivo", expression)))));
  }

  private static Graph waitingThen(Node wait, Node next) {
    return graph(List.of(node("s", NodeKind.START), wait, next),
        List.of(link("s", wait.id()),
            link(wait.id(), Ports.RECEIVED, next.id())))
        .withDeclarations(SignalGraphs.declarations());
  }

  @Test
  void theNextStepsReadTheDataOfTheCapturedSignal() {
    Node echo = echoing("etapas.aviso.motivo");
    Graph byWait = waitingThen(capturing(waiting("w", "parada"), "aviso"),
        echo);
    Graph byBoundary = graph(
        List.of(node("s", NodeKind.START), stoppable(), end("e"),
            capturing(catching("b", "t", "parada"), "aviso"), echo),
        List.of(link("s", "t"), link("t", "e"), link("b", "x")))
        .withDeclarations(SignalGraphs.declarations());

    for (Graph drawn : List.of(byWait, byBoundary)) {
      RunDriver run = RunDriver.started(drawn).receive(notice());

      assertEquals(NOTICE, run.effect(RunEffect.SignalThrown.class).values());
    }
  }

  @Test
  void theNextStepsReadTheExitOfAWaitResolvedByASignal() {
    Node plain = waiting("w", "parada");

    for (Node wait : List.of(plain, capturing(plain, "aviso"))) {
      RunDriver run = RunDriver
          .started(waitingThen(wait, echoing("etapas.w.saida")))
          .receive(notice());

      assertEquals("Evento recebido", run.state().data().get("w").exit());
      assertEquals(Map.of("motivo", "Evento recebido"),
          run.effect(RunEffect.SignalThrown.class).values());
    }
  }

  @Test
  void aValueThatDoesNotFitTheAwaitedSignalIsAProblemOfTheWait() {
    RunDriver run = RunDriver
        .started(awaiting(capturing(waiting("w", "parada"), "aviso")))
        .receive(new RunSignal(STOP, Map.of("motivo", 5)));

    assertEquals(List.of("next"), run.refs());
    assertEquals(RunPayloads.PAYLOAD_NOT_CAPTURED,
        run.effect(RunEffect.NodeProblem.class).code());
    assertEquals(Map.of(), run.values("w"));
  }

  @Test
  void theSignalFromOutsideNobodyListensToChangesNothing() {
    RunDriver run = RunDriver.started(awaiting(waiting("w", "parada")));
    RunState before = run.state();

    assertEquals(RunRefusal.NOT_ACTIONABLE,
        run.refuse(new RunSignal(CLOSED, NOTICE)));
    assertEquals(before, run.state());
    assertEquals(List.of("next"), run.receive(notice()).refs());
  }

  @Test
  void aFinishedRunRefusesTheSignalFromOutside() {
    RunDriver run = RunDriver.started(awaiting(waiting("w", "parada")))
        .receive(notice()).apply(complete("next"));

    assertEquals(RunRefusal.NOT_RUNNING, run.refuse(notice()));
  }
}
