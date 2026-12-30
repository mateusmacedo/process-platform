package dev.processplatform.inference.domain.model;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** As faixas dos valores do laço. */
class LoopValuesTest {

  private static final Duration SECOND = Duration.ofSeconds(1);

  private static void assertRejected(int turns, int reads, int parts,
      int refusals, Duration readTimeout) {
    assertThrows(IllegalArgumentException.class,
        () -> new LoopLimits(turns, reads, parts, refusals, readTimeout));
  }

  @Test
  void refusesLimitsOutOfRange() {
    assertRejected(0, 8, 60, 3, SECOND);
    assertRejected(70, -1, 60, 3, SECOND);
    assertRejected(70, 8, -1, 3, SECOND);
    assertRejected(70, 8, 60, 0, SECOND);
    assertRejected(70, 8, 60, 3, Duration.ZERO);
    assertRejected(70, 8, 60, 3, SECOND.negated());
  }

  @Test
  void refusesATurnWithoutRoomForTheAnswer() {
    assertThrows(IllegalArgumentException.class,
        () -> new TurnRequest(InferenceProvider.ANTHROPIC, "instruções",
            Map.of(), List.of(), List.of(), 0, SECOND));
  }
}
