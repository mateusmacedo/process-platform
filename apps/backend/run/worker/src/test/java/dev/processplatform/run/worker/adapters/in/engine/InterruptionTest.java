package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.RunEffect;

/** Qual borda interrompeu a etapa no passo, por gatilho e por endereço. */
class InterruptionTest {

  private static final String STEP = "a";
  private static final String NAME = "Cobrança";
  private static final String BOUNDARY = "b";
  private static final String BOUNDARY_NAME = "Prazo";
  private static final String TOKEN = "token-1";

  private static RunEffect byTime(boolean interrupting) {
    return new RunEffect.BoundaryTriggered(STEP, TOKEN, NAME, BOUNDARY,
        BOUNDARY_NAME, EventDefinition.Type.TIMER, interrupting, List.of(), 0);
  }

  private static RunEffect byEscalation(boolean interrupting) {
    return new RunEffect.EscalationCaught(STEP, NAME, BOUNDARY, BOUNDARY_NAME,
        "LATE", interrupting);
  }

  private static RunEffect bySignal(boolean interrupting) {
    return new RunEffect.SignalCaught(STEP, NAME, BOUNDARY, BOUNDARY_NAME,
        "parada.geral", interrupting);
  }

  private static RunEffect byMessage(boolean interrupting) {
    return new RunEffect.MessageCaught(STEP, TOKEN, NAME, BOUNDARY,
        BOUNDARY_NAME, "pedido.cancelado", interrupting, List.of());
  }

  private static RunEffect byPerson(boolean interrupting) {
    return new RunEffect.ExceptionRaised(STEP, NAME, BOUNDARY, BOUNDARY_NAME,
        interrupting, null);
  }

  private static RunEffect byError() {
    return new RunEffect.ErrorCaught(STEP, NAME, BOUNDARY, BOUNDARY_NAME,
        "NO_STOCK");
  }

  static Stream<Arguments> interrupting() {
    return Stream.of(Arguments.of(byTime(true), "timer", null),
        Arguments.of(byError(), "error", null),
        Arguments.of(byEscalation(true), "escalation", null),
        Arguments.of(bySignal(true), "signal", null),
        Arguments.of(byMessage(true), "message", "pedido.cancelado"),
        Arguments.of(byPerson(true), Interruption.PERSON, null));
  }

  static Stream<RunEffect> leavingTheActivity() {
    return Stream.of(byTime(false), byEscalation(false), bySignal(false),
        byMessage(false), byPerson(false),
        new RunEffect.NodeProblem(STEP, NAME, "timer-not-evaluated", "x"));
  }

  @ParameterizedTest
  @MethodSource("interrupting")
  void eachTriggerSaysWhichBoundaryInterruptedTheStep(RunEffect effect,
      String trigger, String messageName) {
    assertEquals(
        Optional.of(new Interruption(STEP, BOUNDARY, BOUNDARY_NAME, trigger,
            messageName)),
        Interruption.of(STEP, List.of(effect)));
  }

  @ParameterizedTest
  @MethodSource("leavingTheActivity")
  void whatLeavesTheActivityRunningInterruptsNothing(RunEffect effect) {
    assertEquals(Optional.empty(), Interruption.of(STEP, List.of(effect)));
  }

  @Test
  void theBoundaryOfTheBlockInterruptsWhatIsInsideIt() {
    List<RunEffect> effects = List.of(byTime(false), byTime(true));

    assertEquals("timer",
        Interruption.of("a/inner/deep", effects).orElseThrow().trigger());
    assertEquals(Optional.empty(), Interruption.of("ab", effects));
    assertEquals(Optional.empty(), Interruption.of("other", effects));
    assertEquals(Optional.empty(), Interruption.of(STEP, List.of()));
  }
}
