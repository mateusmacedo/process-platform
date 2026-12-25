package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RunTimerTest {

  private static final Instant START = Instant.parse("2026-01-31T12:00:00Z");
  private static final Instant LATER = Instant.parse("2026-01-31T17:20:00Z");

  @ParameterizedTest
  @CsvSource({
      "'',,,", "2026-01-31T12:00, PT1H,,", "2026-01-31T12:00,, R/PT1H, 1",
      ", PT1H, R/PT1H, 1", "2026-01-31,,,", ", 1h,,", ",, R/PT1S, 1",
      ",, R/PT1H,", ",, R/PT1H, 0", "2026-01-31T12:00,,, 1", ", PT1H,, 1"})
  void refusesWhatIsNotOneTimeInItsForm(String timeDate, String timeDuration,
      String timeCycle, Integer occurrence) {
    assertThrows(IllegalArgumentException.class, () -> new RunTimer(timeDate,
        timeDuration, timeCycle, occurrence, null));
  }

  @Test
  void theDateDoesNotDependOnWhenTheClockArmed() {
    RunTimer timer = new RunTimer("2026-02-01T09:00", null);

    assertEquals(Instant.parse("2026-02-01T09:00:00Z"), timer.dueAt(START));
    assertEquals(Instant.parse("2026-02-01T09:00:00Z"),
        timer.startedFrom(START).dueAt(LATER));
  }

  @Test
  void theDurationCountsFromTheStartOnceItIsKnown() {
    RunTimer timer = new RunTimer(null, "PT1H");

    assertEquals(LATER.plusSeconds(3600), timer.dueAt(LATER));
    assertEquals(START.plusSeconds(3600),
        timer.startedFrom(START).dueAt(LATER));
  }

  @Test
  void theStartOfTheCountDoesNotChange() {
    RunTimer started = RunTimer.every("R/PT1H").startedFrom(START);

    assertSame(started, started.startedFrom(LATER));
  }

  @Test
  void eachOccurrenceCountsFromTheStartAndNotFromTheLateFiring() {
    RunTimer first = RunTimer.every("R3/PT1H").startedFrom(START);
    RunTimer second = first.following().orElseThrow();
    RunTimer third = second.following().orElseThrow();

    assertEquals(new RunTimer(null, null, "R3/PT1H", 2, START), second);
    assertEquals(START.plusSeconds(3600), first.dueAt(LATER));
    assertEquals(START.plusSeconds(7200), second.dueAt(LATER));
    assertEquals(START.plusSeconds(10800), third.dueAt(LATER));
    assertEquals(Optional.empty(), third.following());
  }

  @Test
  void withoutTheStartTheOccurrenceCountsFromTheInstantItArmed() {
    RunTimer second = RunTimer.every("R2/PT1H").following().orElseThrow();

    assertEquals(new RunTimer(null, null, "R2/PT1H", 2, null), second);
    assertEquals(LATER.plusSeconds(3600), second.dueAt(LATER));
    assertEquals(Optional.empty(), second.following());
  }

  @Test
  void theWrittenEndStopsTheCycleBeforeTheNumber() {
    String written = "R9/PT1H/2026-01-31T13:00";
    RunTimer first = RunTimer.every(written).startedFrom(START.plusSeconds(1));

    assertEquals(Instant.parse("2026-01-31T13:00:00Z"), first.dueAt(LATER));
    assertEquals(Optional.empty(), first.following());
  }

  @Test
  void theCycleThatIsAllInThePastIsDueAtOnceAndOnlyOnce() {
    RunTimer first = RunTimer.every("R3/2020-01-01T00:00/P1D")
        .startedFrom(START);

    assertEquals(START, first.dueAt(LATER));
    assertEquals(Optional.empty(), first.following());
  }

  @Test
  void theTimeThatDoesNotRepeatHasNothingToFollow() {
    assertEquals(Optional.empty(), RunTimer.at(START).following());
    assertEquals(Optional.empty(),
        new RunTimer(null, "PT1H").startedFrom(START).following());
  }
}
