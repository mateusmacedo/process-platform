package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class IsoTimeTest {

  private static final Instant START = Instant.parse("2026-01-31T12:00:00Z");

  @ParameterizedTest
  @CsvSource({
      "2026-12-25T10:00, 2026-12-25T10:00:00Z",
      "2026-12-25T10:00:30, 2026-12-25T10:00:30Z",
      "2026-12-25T10:00:30.5, 2026-12-25T10:00:30.500Z",
      "2026-12-25T10:00Z, 2026-12-25T10:00:00Z",
      "2026-12-25T10:00:00-03:00, 2026-12-25T13:00:00Z"})
  void readsTheInstantOfADateWithATime(String written, Instant expected) {
    assertTrue(IsoTime.isMoment(written));
    assertEquals(expected, IsoTime.momentOf(written));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {
      "2026-12-25", "10:00", "2026-02-30T10:00", "2026-12-25T25:00",
      "2026-12-25 10:00", "25/12/2026 10:00", "PT30M"})
  void refusesWhatDoesNotMarkAnInstant(String written) {
    assertFalse(IsoTime.isMoment(written));
    assertNull(IsoTime.momentOf(written));
  }

  @ParameterizedTest
  @CsvSource({
      "PT30M, 2026-01-31T12:30:00Z",
      "PT1.5S, 2026-01-31T12:00:01.500Z",
      "P2W, 2026-02-14T12:00:00Z",
      "P1M, 2026-02-28T12:00:00Z",
      "PT1M, 2026-01-31T12:01:00Z",
      "P1DT2H, 2026-02-01T14:00:00Z",
      "P1Y2M3D, 2027-04-03T12:00:00Z",
      "PT0S, 2026-01-31T12:00:00Z"})
  void countsTheDurationInTheCalendarFromTheStart(String written,
      Instant expected) {
    assertTrue(IsoTime.isDuration(written));
    assertEquals(expected, IsoTime.after(START, written));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {
      "P", "PT", "P1DT", "P5", "PT5", "-P1D", "P-1D", "p1d", "30M",
      "PT1H30", "P1H", "P1234567D", "2026-12-25T10:00"})
  void refusesWhatIsNotADuration(String written) {
    assertFalse(IsoTime.isDuration(written));
    assertNull(IsoTime.after(START, written));
  }

  @Test
  void theTimerHasEitherADateOrADuration() {
    Instant due = Instant.parse("2026-12-25T10:00:00Z");

    assertEquals(due, new RunTimer("2026-12-25T10:00", null).dueAt(START));
    assertEquals(due, RunTimer.at(due).dueAt(START));
    assertEquals(Instant.parse("2026-02-01T12:00:00Z"),
        new RunTimer(null, "P1D").dueAt(START));
  }

  @ParameterizedTest
  @CsvSource(value = {
      "null, null", "2026-12-25T10:00, PT1H", "2026-12-25, null",
      "null, 1 hora"}, nullValues = "null")
  void refusesATimerWithoutOneValidTime(String date, String duration) {
    assertThrows(IllegalArgumentException.class,
        () -> new RunTimer(date, duration));
  }
}
