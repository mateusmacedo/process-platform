package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class MessageRetentionTest {

  private static final Instant ARRIVED = Instant
      .parse("2026-12-25T10:00:00Z");

  @Test
  void readsTheIntervalOfTheDeclaration() {
    assertEquals(Optional.of(Duration.ofHours(24)),
        MessageRetention.of(" PT24H "));
    assertEquals(Optional.of(MessageRetention.MIN),
        MessageRetention.of("PT1M"));
    assertEquals(Optional.of(MessageRetention.MAX),
        MessageRetention.of("P30D"));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {" ", "24h", "PT59S", "-PT1H", "P31D"})
  void aMissingOrUnusableIntervalKeepsNothing(String written) {
    assertEquals(Optional.empty(), MessageRetention.of(written));
    assertEquals(Optional.empty(),
        MessageRetention.expiresAt(ARRIVED, written));
  }

  @Test
  void theMessageExpiresAtTheEndOfTheInterval() {
    assertEquals(Optional.of(Instant.parse("2026-12-27T10:00:00Z")),
        MessageRetention.expiresAt(ARRIVED, "P2D"));
  }
}
