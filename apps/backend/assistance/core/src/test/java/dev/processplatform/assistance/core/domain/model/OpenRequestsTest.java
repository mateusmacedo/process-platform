package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;

class OpenRequestsTest {

  private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");
  private static final Instant LATER = NOW.plusSeconds(120);

  @Test
  void holdsThreeRequestsAndRefusesTheFourth() {
    OpenRequests full = with("a", "b", "c");

    assertEquals(3, full.version());
    assertTrue(full.reserving(id("d"), LATER, NOW).isEmpty());
  }

  @Test
  void changesNothingForTheRequestThatAlreadyHoldsASlot() {
    OpenRequests full = with("a", "b", "c");

    assertSame(full, full.reserving(id("a"), LATER, NOW).orElseThrow());
  }

  @Test
  void stopsCountingASlotAtItsDeadline() {
    OpenRequests full = with("a", "b", "c");

    OpenRequests changed = full
        .reserving(id("d"), LATER.plusSeconds(60), LATER)
        .orElseThrow();

    assertEquals(Set.of(id("d")), changed.deadlines().keySet());
  }

  @Test
  void freesTheSlotAndTheExpiredOnesOnRelease() {
    OpenRequests open = with("a", "b")
        .reserving(id("c"), LATER.plusSeconds(60), NOW).orElseThrow();

    OpenRequests released = open.releasing(id("a"), LATER);

    assertEquals(Set.of(id("c")), released.deadlines().keySet());
    assertEquals(open.version() + 1, released.version());
  }

  @Test
  void changesNothingWhenTheRequestHoldsNoSlot() {
    OpenRequests open = with("a");

    assertSame(open, open.releasing(id("b"), NOW));
  }

  private static OpenRequests with(String... ids) {
    OpenRequests open = OpenRequests.none();
    for (String value : ids) {
      open = open.reserving(id(value), LATER, NOW).orElseThrow();
    }
    return open;
  }

  private static SuggestionId id(String value) {
    return new SuggestionId(value);
  }
}
