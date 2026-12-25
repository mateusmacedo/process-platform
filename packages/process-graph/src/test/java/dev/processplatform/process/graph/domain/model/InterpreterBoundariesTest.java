package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.forEach;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.listing;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.startedWithoutClocks;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * As bordas em toda atividade do catálogo: os gatilhos que não são o tempo, nos
 * dois modos, e o que interromper tira.
 */
class InterpreterBoundariesTest {

  private static final String ACTIVITIES = "dev.processplatform.process.graph"
      + ".domain.model.BoundaryGraphs#activities";

  private static final RunSignal CLOSED = new RunSignal(SignalGraphs.CLOSED,
      Map.of());

  private static RunDriver started(Graph drawing) {
    return RunDriver.started(drawing, listing("a", "b"));
  }

  private static long handling(RunDriver run) {
    return run.refs().stream().filter("r-b"::equals).count();
  }

  private static RunEvent cancelled() {
    return new RunEvent.MessageReceived("t", null, MessageGraphs.CANCELLED,
        Map.of());
  }

  private static long messageWaits(RunDriver run) {
    return run.messageWaits().stream()
        .filter(wait -> Objects.equals(wait.exception(), "b")).count();
  }

  @ParameterizedTest
  @MethodSource(ACTIVITIES)
  void aPersonInterruptsAnyActivity(Node activity) {
    RunDriver run = started(
        MessageGraphs.guarded(activity, exception("b", "t")));

    run.apply(raise("t", "b"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(Map.of(), run.state().collections());
    assertTrue(run.effect(RunEffect.ExceptionRaised.class).interrupting());
  }

  @ParameterizedTest
  @MethodSource(ACTIVITIES)
  void aPersonOpensAnotherPathWithoutLeavingAnyActivity(Node activity) {
    RunDriver run = started(MessageGraphs.guarded(activity,
        nonInterrupting(exception("b", "t"))));
    List<String> before = run.refs();

    run.apply(raise("t", "b")).apply(raise("t", "b"));

    assertEquals(2, handling(run));
    assertTrue(run.refs().containsAll(before));
  }

  @ParameterizedTest
  @MethodSource(ACTIVITIES)
  void theSignalInterruptsAnyActivityAndTheSubscriptionCloses(
      Node activity) {
    RunDriver run = started(SignalGraphs.guarded(activity,
        SignalGraphs.catching("b", "t", "fechado")));
    assertEquals(1, RunSubscriptions.of(run.plan(), run.state()).size());

    run.receive(CLOSED);

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(List.of(), RunSubscriptions.of(run.plan(), run.state()));
  }

  @ParameterizedTest
  @MethodSource(ACTIVITIES)
  void theSignalRepeatsWithoutLeavingAnyActivity(Node activity) {
    RunDriver run = started(SignalGraphs.guarded(activity,
        nonInterrupting(SignalGraphs.catching("b", "t", "fechado"))));
    List<String> before = run.refs();

    run.receive(CLOSED).receive(CLOSED);

    assertEquals(2, handling(run));
    assertTrue(run.refs().containsAll(before));
    assertEquals(1, RunSubscriptions.of(run.plan(), run.state()).size());
  }

  @ParameterizedTest
  @MethodSource(ACTIVITIES)
  void theMessageInterruptsAnyActivityAndTheWaitCloses(Node activity) {
    RunDriver run = started(MessageGraphs.guarded(activity,
        MessageGraphs.catching("b", "t", "cancelado")));
    assertEquals(1, messageWaits(run));

    run.apply(cancelled());

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(0, messageWaits(run));
  }

  @ParameterizedTest
  @MethodSource(ACTIVITIES)
  void theMessageRepeatsWithoutLeavingAnyActivity(Node activity) {
    RunDriver run = started(MessageGraphs.guarded(activity,
        nonInterrupting(MessageGraphs.catching("b", "t", "cancelado"))));
    List<String> before = run.refs();

    run.apply(cancelled()).apply(cancelled());

    assertEquals(2, handling(run));
    assertTrue(run.refs().containsAll(before));
    assertEquals(1, messageWaits(run));
  }

  private static Stream<Node> thatFail() {
    return Stream.of(node("t", NodeKind.AUTOMATED_TASK),
        node("t", NodeKind.SEND_MESSAGE), forEach("t", 2));
  }

  @ParameterizedTest
  @MethodSource("thatFail")
  void theErrorOfTheActivityIsCaughtByCode(Node activity) {
    RunDriver run = started(ErrorGraphs.guarded(activity,
        ErrorGraphs.catching("other", "t", "credito"),
        ErrorGraphs.catching("b", "t", "estoque")));

    run.apply(new RunEvent.ActivityFailed("t", null, ErrorGraphs.STOCK_CODE,
        Map.of()));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(Map.of(), run.state().collections());
  }

  @Test
  void interruptingTheForEachByHandLeavesEveryItem() {
    RunDriver run = started(MessageGraphs.guarded(forEach("t", 2),
        exception("b", "t")));
    assertEquals(List.of("t", "t"), run.refs());

    run.apply(raise("t", "b"));

    assertEquals(List.of("r-b"), run.refs());
    run.apply(complete("r-b"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void anEarlierSemanticsLeavesOnlyTheItemThePersonChose() {
    RunDriver run = startedWithoutClocks(
        MessageGraphs.guarded(forEach("t", 2), exception("b", "t")),
        listing("a", "b"));

    run.apply(raise("t", "b"));

    assertEquals(List.of("t", "r-b"), run.refs());
  }

  @Test
  void theOtherActivationOfTheSameStepStaysActive() {
    RunLevel plan = RunGraphs.plan(MessageGraphs.guarded(RunGraphs.task("t"),
        exception("b", "t")));
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-1", "t", RunToken.State.PENDING),
            new RunToken("token-2", "t", RunToken.State.PENDING)),
        3, List.of(), Map.of(), null, null);

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .apply(plan, state, new RunEvent.Raise("t", "token-2", "b", null));

    List<RunToken> tokens = ((InterpreterResult.Accepted) result).state()
        .tokens();
    assertEquals("token-1", tokens.get(0).id());
    assertEquals(List.of("t", "r-b"),
        tokens.stream().map(RunToken::ref).toList());
  }

  @Test
  void aBoundaryWithoutTheModeInterrupts() {
    RunStep.Boundary written = RunGraphs
        .plan(MessageGraphs.guarded(RunGraphs.task("t"),
            exception("b", "t")))
        .step("t").orElseThrow().boundary("b");

    assertTrue(written.interrupting());
    assertFalse(written.hasClock());
  }
}
