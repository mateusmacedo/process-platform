package dev.processplatform.inference.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;

/** A continuação e os tokens de cache nos valores da porta. */
class TurnContinuationValuesTest {

  private static final String SECRET = "RACIOCINIO-DO-MODELO";

  private record Thought(String content, long outputTokens)
      implements
        TurnContinuation {
  }

  private static final TurnContinuation THOUGHT = new Thought(SECRET, 3);

  private static TurnEnded ended(TurnContinuation continuation) {
    return new TurnEnded(TurnStatus.COMPLETED, InferenceUsage.NONE,
        Duration.ZERO, continuation);
  }

  @Test
  void theEarlierConstructorsCarryNoContinuation() {
    assertNull(new PastTurn(List.of()).continuation());
    assertNull(new TurnEnded(TurnStatus.COMPLETED, InferenceUsage.NONE,
        Duration.ZERO).continuation());
  }

  @Test
  void aPastTurnSaysOnlyWhetherThereIsAContinuation() {
    String present = new PastTurn(List.of(), THOUGHT).toString();
    String absent = new PastTurn(List.of()).toString();

    assertFalse(present.contains(SECRET), present);
    assertTrue(present.contains("continuation=present"), present);
    assertTrue(absent.contains("continuation=absent"), absent);
  }

  @Test
  void anEndOfTurnSaysOnlyWhetherThereIsAContinuation() {
    String present = ended(THOUGHT).toString();
    String absent = ended(null).toString();

    assertFalse(present.contains(SECRET), present);
    assertTrue(present.contains("continuation=present"), present);
    assertTrue(absent.contains("continuation=absent"), absent);
  }

  @Test
  void theEarlierUsageConstructorHasNoCacheTokens() {
    InferenceUsage used = new InferenceUsage("m", 10, 2, 5);

    assertEquals(0, used.cacheReadTokens());
    assertEquals(0, used.cacheWriteTokens());
  }

  @Test
  void addingUsageAddsTheCacheTokens() {
    InferenceUsage sum = new InferenceUsage("m", 100, 2, 5, 60, 20)
        .plus(new InferenceUsage("m", 50, 1, 4, 30, 5));

    assertEquals(new InferenceUsage("m", 150, 3, 9, 90, 25), sum);
  }

  @Test
  void refusesNegativeCacheReadTokens() {
    assertThrows(IllegalArgumentException.class,
        () -> new InferenceUsage("m", 10, 2, 5, -1, 0));
  }

  @Test
  void refusesNegativeCacheWriteTokens() {
    assertThrows(IllegalArgumentException.class,
        () -> new InferenceUsage("m", 10, 2, 5, 0, -1));
  }
}
