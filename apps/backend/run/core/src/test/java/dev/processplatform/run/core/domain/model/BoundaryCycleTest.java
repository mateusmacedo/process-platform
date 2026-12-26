package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.RunTimer;

/** A ocorrência, o total e o que ficou para trás no ciclo de uma borda. */
class BoundaryCycleTest {

  private static final Instant START = Instant.parse("2026-12-25T12:00:00Z");
  private static final String THREE_HOURS = "R3/PT1H";
  private static final String EVERY_HOUR = "R/PT1H";

  private static BoundaryCycle cycle(String text, int occurrence) {
    return new BoundaryCycle(text, occurrence, START);
  }

  @Test
  void theClockThatDoesNotRepeatHasNoCycle() {
    assertEquals(Optional.empty(),
        BoundaryCycle.of(new RunTimer(null, "PT1H"), START));
  }

  @Test
  void theClockJustArmedCountsFromTheInstantItArmed() {
    assertEquals(Optional.of(cycle(THREE_HOURS, 1)),
        BoundaryCycle.of(RunTimer.every(THREE_HOURS), START));
  }

  @Test
  void theFollowingOccurrenceKeepsTheStartOfTheCounting() {
    RunTimer second = new RunTimer(null, null, THREE_HOURS, 2, START);

    assertEquals(Optional.of(cycle(THREE_HOURS, 2)),
        BoundaryCycle.of(second, START.plusSeconds(9_000)));
  }

  @Test
  void theClockOfTheCycleIsDueAtTheInstantOfItsOccurrence() {
    RunTimer timer = cycle(THREE_HOURS, 2).timer();

    assertEquals(new RunTimer(null, null, THREE_HOURS, 2, START), timer);
    assertEquals(Instant.parse("2026-12-25T14:00:00Z"),
        timer.dueAt(START.plusSeconds(9_000)));
  }

  @ParameterizedTest
  @CsvSource({"R3/PT1H,3", "R500000/PT1M,500000",
      "R3/2026-12-25T10:30:00Z/PT1H,1", "R2/2020-01-01T00:00:00Z/PT1H,1",
      "R/PT1H/2026-12-25T15:00:00Z,4", "R2/PT1H/2026-12-25T15:00:00Z,2"})
  void theCycleThatEndsSaysHowManyOccurrencesItHas(String text, int total) {
    assertEquals(Optional.of(total), cycle(text, 1).occurrences());
  }

  @ParameterizedTest
  @ValueSource(strings = {EVERY_HOUR, "R/2026-12-25T10:30:00Z/PT1H",
      "R/2026-12-25T10:00:00Z/2026-12-25T11:00:00Z"})
  void theCycleWithoutAnEndHasNoTotal(String text) {
    assertEquals(Optional.empty(), cycle(text, 1).occurrences());
  }

  @ParameterizedTest
  @CsvSource({"2026-12-25T13:59:59Z,0", "2026-12-25T14:00:00Z,0",
      "2026-12-25T14:00:01Z,1", "2026-12-25T16:30:00Z,3"})
  void theOccurrencesLeftBehindCountFromTheOneTheClockWaitsFor(Instant now,
      int overdue) {
    assertEquals(overdue, cycle(EVERY_HOUR, 2).overdue(now));
  }

  @Test
  void theOccurrencesLeftBehindStopAtTheEndOfTheCycle() {
    assertEquals(2,
        cycle(THREE_HOURS, 2).overdue(Instant.parse("2027-01-01T00:00:00Z")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT1H", "R0/PT1H", "R/PT30S", "sempre"})
  void theTextHasToBeACycle(String text) {
    assertThrows(IllegalArgumentException.class, () -> cycle(text, 1));
  }

  @Test
  void theOccurrenceCountsFromOneAndTheStartIsRequired() {
    assertThrows(IllegalArgumentException.class, () -> cycle(EVERY_HOUR, 0));
    assertThrows(NullPointerException.class,
        () -> new BoundaryCycle(EVERY_HOUR, 1, null));
  }
}
