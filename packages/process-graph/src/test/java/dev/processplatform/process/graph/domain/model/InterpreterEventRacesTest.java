package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.GATEWAY;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.cancelled;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.clock;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.order;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racing;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racingInside;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racingTwice;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.stop;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** A decisão por evento (BPMN 10.5.6 e 13.3.4): o primeiro evento decide. */
class InterpreterEventRacesTest {

  private static final Map<String, Object> CARGO = Map.of("numero", 7.0,
      "cliente", "ACME");

  private static RunEvent received(String step, String message) {
    return new RunEvent.MessageReceived(step, null, message, CARGO);
  }

  private static RunEvent due(String step) {
    return new RunEvent.DeadlineReached(step, null, null);
  }

  private static RunSignal stopping() {
    return new RunSignal(SignalGraphs.STOP, Map.of("motivo", "prazo"));
  }

  private static RunEffect.EventRaceDecided decisionOf(RunDriver run) {
    return run.effect(RunEffect.EventRaceDecided.class);
  }

  private static List<String> lostSteps(RunDriver run) {
    return decisionOf(run).lost().stream().map(RunEffect.LostWait::step)
        .toList();
  }

  private static List<String> tokensAt(RunDriver run, String step) {
    return run.state().tokens().stream()
        .filter(token -> token.ref().equals(step)).map(RunToken::id).toList();
  }

  private static boolean raced(RunDriver run) {
    return run.effects().stream()
        .anyMatch(RunEffect.EventRaceDecided.class::isInstance);
  }

  @Test
  void waitsInEveryTargetAtTheSameTime() {
    RunDriver run = RunDriver
        .started(racing(clock("clk"), order("o"), stop("p")));

    assertEquals(List.of("clk", "o", "p"), run.refs());
    assertFalse(raced(run));
  }

  @Test
  void theMessageThatArrivesFirstClosesTheOtherWaits() {
    RunDriver run = RunDriver
        .started(racing(clock("clk"), order("o"), stop("p")));

    run.apply(received("o", ORDER));

    assertEquals(List.of("t-o"), run.refs());
    assertEquals(List.of("clk", "p"), lostSteps(run));
    assertEquals(List.of(), run.state().stepTimers());
    assertEquals("p",
        run.effect(RunEffect.SubscriptionClosed.class).step());
  }

  @Test
  void theClockThatIsDueFirstClosesTheOtherWaits() {
    RunDriver run = RunDriver.started(racing(clock("clk"), order("o")));

    run.apply(due("clk"));

    assertEquals(List.of("t-clk"), run.refs());
    assertEquals(List.of("o"), lostSteps(run));
    assertEquals(List.of(), run.messageWaits());
    assertEquals("o", run.effect(RunEffect.MessageWaitClosed.class).step());
  }

  @Test
  void theSignalThatArrivesFirstClosesTheOtherWaits() {
    RunDriver run = RunDriver.started(racing(order("o"), stop("p")));

    run.receive(stopping());

    assertEquals(List.of("t-p"), run.refs());
    assertEquals(List.of("o"), lostSteps(run));
  }

  @Test
  void theReceiveTaskIsAlsoATarget() {
    RunDriver run = RunDriver.started(
        racing(receiving("r", "pedido"), receiving("c", "cancelado")));

    run.apply(received("c", CANCELLED));

    assertEquals(List.of("t-c"), run.refs());
    assertEquals(List.of("r"), lostSteps(run));
  }

  @Test
  void theDecisionNamesTheGatewayTheWinnerAndEachLostWait() {
    RunDriver run = RunDriver.started(racing(order("o"), cancelled("c")));
    String winner = tokensAt(run, "c").getFirst();
    String loser = tokensAt(run, "o").getFirst();

    run.apply(received("c", CANCELLED));

    assertEquals(new RunEffect.EventRaceDecided(GATEWAY, GATEWAY, "c", "c",
        winner, List.of(new RunEffect.LostWait("o", loser, "o"))),
        decisionOf(run));
  }

  @Test
  void theDecisionComesBeforeTheStepThatWon() {
    RunDriver run = RunDriver.started(racing(order("o"), cancelled("c")));

    run.apply(received("c", CANCELLED));

    assertEquals(
        List.of(RunEffect.EventRaceDecided.class,
            RunEffect.StepResolved.class),
        run.effects().stream().limit(2).map(Object::getClass).toList());
  }

  @Test
  void theEventThatArrivesAfterTheDecisionIsRefused() {
    RunDriver run = RunDriver.started(racing(clock("clk"), order("o")));
    String late = tokensAt(run, "clk").getFirst();

    run.apply(received("o", ORDER));

    assertEquals(RunRefusal.UNKNOWN_TOKEN,
        run.refuse(new RunEvent.DeadlineReached("clk", late, null)));
  }

  @Test
  void theSignalThatArrivesAfterTheDecisionReachesNobody() {
    RunDriver run = RunDriver.started(racing(order("o"), stop("p")));

    run.apply(received("o", ORDER));

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(stopping()));
    assertEquals(List.of("t-o"), run.refs());
  }

  @Test
  void theWinnerKeepsTheDataOfTheEvent() {
    RunDriver run = RunDriver.started(
        racing(clock("clk"), receiving("r", "pedido", "pedido")));

    run.apply(received("r", ORDER));

    assertEquals(7.0, run.values("r").get("pedido.numero"));
  }

  @Test
  void eachPassageDecidesOnlyItsOwnRace() {
    RunDriver run = RunDriver
        .started(racingTwice(clock("clk"), order("o")));
    run.apply(complete("a")).apply(complete("b"));
    List<String> clocks = tokensAt(run, "clk");
    List<String> orders = tokensAt(run, "o");

    run.apply(new RunEvent.MessageReceived("o", orders.getLast(), ORDER,
        CARGO));

    assertEquals(List.of(clocks.getFirst()), tokensAt(run, "clk"));
    assertEquals(List.of(orders.getFirst()), tokensAt(run, "o"));
  }

  @Test
  void theRacesThatRemainStillPairAfterOneIsDecided() {
    RunDriver run = RunDriver
        .started(racingTwice(clock("clk"), order("o")));
    run.apply(complete("a")).apply(complete("b"));

    run.apply(due("clk")).apply(received("o", ORDER));

    assertEquals(List.of("t-clk", "t-o"), run.refs());
    assertEquals(List.of("clk"), lostSteps(run));
  }

  @Test
  void theSameSignalDecidesEachPassageOnce() {
    RunDriver run = RunDriver.started(racingTwice(order("o"), stop("p")));
    run.apply(complete("a")).apply(complete("b"));

    run.receive(stopping());

    assertEquals(List.of("t-p", "t-p"), run.refs());
  }

  @Test
  void anInterruptedSubprocessEndsTheRaceWithoutADecision() {
    RunDriver run = RunDriver.started(racingInside(
        SignalGraphs.catching("b", "sp", "parada"), clock("clk"),
        order("o")));

    run.receive(stopping());

    assertEquals(List.of("r-b"), run.refs());
    assertFalse(raced(run));
  }

  @Test
  void theRaceInsideASubprocessDecidesByItsAddress() {
    RunDriver run = RunDriver.started(racingInside(
        SignalGraphs.catching("b", "sp", "parada"), clock("clk"),
        order("o")));

    run.apply(received("sp/o", ORDER));

    assertEquals("sp/" + GATEWAY, decisionOf(run).step());
    assertEquals(List.of("sp/clk"), lostSteps(run));
    assertEquals(List.of("sp", "sp/t-o"), run.refs());
  }

  @Test
  void theStepOutsideARaceDecidesNothing() {
    RunDriver run = RunDriver
        .started(FlowEventGraphs.chain(clock("clk")));

    run.apply(due("clk"));

    assertFalse(raced(run));
  }

  @Test
  void theLostWaitIsNotAStepTheRunHasDone() {
    RunDriver run = RunDriver.started(racing(clock("clk"), order("o")));

    run.apply(received("o", ORDER));

    Map<String, RunStepStates.State> states = RunStepStates.of(run.plan(),
        run.state());
    assertEquals(RunStepStates.State.DONE, states.get("o"));
    assertFalse(states.containsKey("clk"));
  }

  private static InterpreterResult resumedAt(String step) {
    return new Interpreter(new ScriptedExpressions()).resume(
        RunGraphs.plan(racing(clock("clk"), order("o"))),
        new ResumeEntry(step, "token-1", 2, List.of(), Map.of(), Map.of(),
            null, null, null));
  }

  @Test
  void aRunIsNotResumedInOneWaitOfTheRace() {
    assertEquals(new InterpreterResult.Refused(RunRefusal.RESUME_IN_PARALLEL),
        resumedAt("o"));
  }

  @Test
  void aRunIsResumedAfterTheRace() {
    assertInstanceOf(InterpreterResult.Accepted.class, resumedAt("t-o"));
  }

  @Test
  void theDecisionAlwaysSaysWhatItDecided() {
    List<RunEffect.LostWait> none = List.of();

    assertThrows(NullPointerException.class,
        () -> new RunEffect.EventRaceDecided(null, "g", "w", "w", "t", none));
    assertThrows(NullPointerException.class,
        () -> new RunEffect.LostWait("w", null, "w"));
  }
}
