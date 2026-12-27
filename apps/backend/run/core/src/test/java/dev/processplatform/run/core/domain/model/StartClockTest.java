package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.core.domain.model.StartClock.Overdue;

/** As ocorrências de um Início por tempo, contadas da ativação do vínculo. */
class StartClockTest {

  private static StartClock cycle(String cycle) {
    return new StartClock(new StartSchedule(null, cycle, null), ACTIVATED);
  }

  private static StartClock date(String date) {
    return new StartClock(new StartSchedule(date, null, null), ACTIVATED);
  }

  @Test
  void onlyTheDateBeforeTheActivationIsPast() {
    assertTrue(date("2026-12-10T11:59Z").isPastDate(ACTIVATED));
    assertFalse(date("2026-12-10T12:00Z").isPastDate(ACTIVATED));
    assertFalse(cycle("R/2026-12-01T09:00Z/P1D").isPastDate(ACTIVATED));
  }

  @Test
  void nothingIsOverdueBeforeTheNextOccurrence() {
    StartClock clock = cycle("R/PT1M");

    assertEquals(new Overdue(0, List.of()),
        clock.overdueAt(ACTIVATED.plusSeconds(59), 0));
    assertEquals(new Overdue(0, List.of()),
        clock.overdueAt(ACTIVATED.plusSeconds(90), 1));
  }

  @Test
  void theOccurrenceDueRightNowCounts() {
    assertEquals(new Overdue(1, List.of(ACTIVATED.plusSeconds(60))),
        cycle("R/PT1M").overdueAt(ACTIVATED.plusSeconds(60), 0));
  }

  @Test
  void theOverdueOnesAreCountedAndOnlyTheEarliestListed() {
    Overdue overdue = cycle("R/PT1M")
        .overdueAt(ACTIVATED.plus(Duration.ofSeconds(630)), 0);

    assertEquals(10, overdue.count());
    assertEquals(
        IntStream.rangeClosed(1, 5)
            .mapToObj(minute -> ACTIVATED.plus(Duration.ofMinutes(minute)))
            .toList(),
        overdue.earliest());
  }

  @Test
  void theOverdueOnesStartAfterTheOnesThatHaveOccurred() {
    Overdue overdue = cycle("R/PT1M")
        .overdueAt(ACTIVATED.plus(Duration.ofMinutes(10)), 8);

    assertEquals(new Overdue(2,
        List.of(ACTIVATED.plus(Duration.ofMinutes(9)),
            ACTIVATED.plus(Duration.ofMinutes(10)))),
        overdue);
  }

  @Test
  void theFiniteCycleHasNoMoreOverdueThanItsTotal() {
    assertEquals(3, cycle("R3/PT1M")
        .overdueAt(ACTIVATED.plus(Duration.ofHours(1)), 0).count());
  }

  @Test
  void theSameScheduleKeepsTheEarlierCount() {
    StartClock earlier = new StartClock(
        new StartSchedule(null, "R/PT1M", null), ACTIVATED.minusSeconds(600));
    StartClock fresh = cycle("R/PT1M");
    StartClock other = cycle("R/PT2M");

    assertSame(earlier, fresh.continuing(earlier));
    assertSame(other, other.continuing(earlier));
  }
}
