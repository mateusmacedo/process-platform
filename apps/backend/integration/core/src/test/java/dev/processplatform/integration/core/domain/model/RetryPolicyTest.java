package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class RetryPolicyTest {

  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
  private static final double CENTER = 0.5;

  @Test
  void firstRetryWaitsOneMinuteWhenTheJitterIsAtTheCenter() {
    assertEquals(NOW.plus(Duration.ofMinutes(1)),
        RetryPolicy.nextAttemptAt(1, NOW, () -> CENTER).orElseThrow());
  }

  @Test
  void jitterKeepsEachDelayWithinTwentyPercentOfItsBase() {
    Instant lowest = RetryPolicy.nextAttemptAt(1, NOW, () -> 0.0)
        .orElseThrow();
    Instant highest = RetryPolicy.nextAttemptAt(1, NOW, () -> 0.999999)
        .orElseThrow();

    assertEquals(NOW.plusSeconds(48), lowest);
    assertEquals(NOW.plusSeconds(72), highest);
  }

  @Test
  void followsTheScheduleOfTheSevenRetries() {
    List<Duration> expected = List.of(
        Duration.ofMinutes(1),
        Duration.ofMinutes(5),
        Duration.ofMinutes(30),
        Duration.ofHours(2),
        Duration.ofHours(6),
        Duration.ofHours(12),
        Duration.ofHours(24));

    for (int attempts = 1; attempts <= 7; attempts++) {
      assertEquals(NOW.plus(expected.get(attempts - 1)),
          RetryPolicy.nextAttemptAt(attempts, NOW, () -> CENTER).orElseThrow(),
          "após " + attempts + " tentativa(s)");
    }
  }

  @Test
  void givesNoNextAttemptOnceTheLimitIsReached() {
    assertFalse(RetryPolicy.nextAttemptAt(RetryPolicy.MAX_ATTEMPTS, NOW,
        () -> CENTER).isPresent());
    assertFalse(RetryPolicy.nextAttemptAt(RetryPolicy.MAX_ATTEMPTS + 1, NOW,
        () -> CENTER).isPresent());
  }

  @Test
  void rejectsACountBelowOne() {
    assertThrows(IllegalArgumentException.class,
        () -> RetryPolicy.nextAttemptAt(0, NOW, () -> CENTER));
  }

  @Test
  void leaseOutlivesTheSixtySecondTimeoutOfTheDeliveryFunction() {
    assertTrue(RetryPolicy.LEASE.compareTo(Duration.ofSeconds(60)) > 0);
  }
}
