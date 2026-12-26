package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunEffect;

/**
 * Qual término tirou a etapa no passo, pelo endereço e pela ordem dos efeitos.
 */
class TerminationsTest {

  private static final RunEffect.ScopeTerminated WHOLE = ended(null, "x");
  private static final RunEffect.ScopeTerminated INNER = ended("sp", "sp/x");

  private static RunEffect.ScopeTerminated ended(String scope, String end) {
    return new RunEffect.ScopeTerminated(scope, end, "Encerrar", List.of(), 1,
        0, 0);
  }

  private static RunEffect caughtAt(String step) {
    return new RunEffect.SignalCaught(step, "Conferência", "b", "Parada",
        "parada.geral", true);
  }

  private static Optional<RunEffect.ScopeTerminated> endOf(String step,
      RunEffect... effects) {
    return Terminations.of(step, List.of(effects));
  }

  @Test
  void theEndOfTheRootTakesEveryStepOut() {
    assertEquals(Optional.of(WHOLE), endOf("a", WHOLE));
    assertEquals(Optional.of(WHOLE), endOf("sp/a", WHOLE));
  }

  @Test
  void theEndOfASubprocessTakesOnlyWhatIsInsideIt() {
    assertEquals(Optional.of(INNER), endOf("sp/a", INNER));
    assertEquals(Optional.of(INNER), endOf("sp/box/a", INNER));
    assertEquals(Optional.empty(), endOf("sp", INNER));
    assertEquals(Optional.empty(), endOf("sp2/a", INNER));
    assertEquals(Optional.empty(), endOf("a", INNER));
  }

  @Test
  void theFirstEndThatCoversTheStepIsTheOneThatTookItOut() {
    assertEquals(Optional.of(INNER), endOf("sp/a", INNER, WHOLE));
    assertEquals(Optional.of(WHOLE), endOf("b", INNER, WHOLE));
  }

  @Test
  void theBoundaryThatInterruptedTheStepBeforeItWins() {
    assertEquals(Optional.empty(), endOf("a", caughtAt("a"), WHOLE));
    assertEquals(Optional.of(WHOLE), endOf("a", WHOLE, caughtAt("a")));
    assertEquals(Optional.of(WHOLE), endOf("b", caughtAt("a"), WHOLE));
  }

  @Test
  void withoutATerminateEndNothingWasTerminated() {
    assertEquals(Optional.empty(), endOf("a"));
    assertEquals(Optional.empty(), endOf("a", caughtAt("a")));
  }
}
