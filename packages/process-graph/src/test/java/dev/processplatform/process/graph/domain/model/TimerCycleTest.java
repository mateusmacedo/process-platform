package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TimerCycleTest {

  private static final Instant START = Instant.parse("2026-01-31T12:00:00Z");
  private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

  /** As primeiras ocorrências, até quatro, separadas por espaço. */
  private static String firstOf(TimerCycle cycle, Instant startedAt) {
    List<String> found = new ArrayList<>();
    for (int previous = 0; previous < 4; previous++) {
      cycle.next(startedAt, previous).map(Instant::toString)
          .ifPresent(found::add);
    }
    return String.join(" ", found);
  }

  private static String lines(String... occurrences) {
    return String.join(" ", occurrences);
  }

  @Test
  void theCycleWithoutStartCountsFromTheStartOfTheCount() {
    assertEquals(
        lines("2026-01-31T13:00:00Z", "2026-01-31T14:00:00Z",
            "2026-01-31T15:00:00Z", "2026-01-31T16:00:00Z"),
        firstOf(TimerCycle.of("R/PT1H"), START));
  }

  @ParameterizedTest
  @CsvSource({
      "R2/PT1H, 2026-01-31T12:00:00Z",
      "R2/2026-01-31T13:00/PT1H, 2026-01-31T12:00:00Z",
      "R2/2026-01-31T13:00/2026-01-31T14:00, 2026-01-31T12:00:00Z",
      "R2/PT1H/2026-01-31T14:00, 2026-01-31T12:00:00Z",
      "R4/2026-01-31T11:00/PT1H, 2026-01-31T12:30:00Z",
      "R/PT1H/2026-01-31T14:00Z, 2026-01-31T12:30:00Z",
      "R9/PT1H/2026-01-31T11:00-03:00, 2026-01-31T12:30:00Z"})
  void everyFormGivesTheSameTwoOccurrences(String written,
      Instant startedAt) {
    assertEquals(lines("2026-01-31T13:00:00Z", "2026-01-31T14:00:00Z"),
        firstOf(TimerCycle.of(written), startedAt));
  }

  @Test
  void theNumberAfterTheLetterIsTheTotalOfOccurrences() {
    TimerCycle cycle = TimerCycle.of("R3/P1D");

    assertEquals(Optional.of(Instant.parse("2026-02-03T12:00:00Z")),
        cycle.next(START, 2));
    assertEquals(Optional.empty(), cycle.next(START, 3));
    assertTrue(cycle.allows(3));
    assertFalse(cycle.allows(4));
  }

  @Test
  void theCycleWithoutNumberDoesNotEnd() {
    TimerCycle cycle = TimerCycle.of("R/PT1M");

    assertTrue(cycle.allows(Integer.MAX_VALUE));
    assertEquals(Optional.of(START.plusSeconds(60_000_060L)),
        cycle.next(START, 1_000_000));
  }

  @ParameterizedTest
  @CsvSource({"R3/PT1H,3", "R1/P1D,1", "R3/2026-01-31T10:00/PT1H,3",
      "R/PT1H,", "R/PT1H/2026-01-31T15:00,"})
  void theTotalIsTheNumberWrittenInTheCycle(String written, Integer total) {
    assertEquals(Optional.ofNullable(total), TimerCycle.of(written).total());
  }

  @ParameterizedTest
  @CsvSource({"R3/PT1H,3", "R500000/PT1M,500000",
      "R3/2026-01-31T10:30/PT1H,1", "R3/2026-01-31T13:00/PT1H,3",
      "R/PT1H/2026-01-31T15:00,4", "R2/PT1H/2026-01-31T15:00,2",
      "R/PT1M/9999-01-31T15:00,2147483647"})
  void theTotalFromAStartLeavesOutTheOccurrencesBeforeIt(String written,
      int total) {
    assertEquals(Optional.of(total), TimerCycle.of(written).total(START));
  }

  @ParameterizedTest
  @ValueSource(strings = {"R2/2020-01-01T00:00/PT1H",
      "R/P1D/2026-01-30T12:00"})
  void theCycleLeftInThePastHasTheOccurrenceOfItsOwnStart(String written) {
    assertEquals(Optional.of(1), TimerCycle.of(written).total(START));
  }

  @Test
  void theCalendarThatRunsOutLeavesTheOccurrenceOfTheStart() {
    TimerCycle cycle = TimerCycle.of("R2/2020-01-01T00:00/P999999Y");

    assertEquals(Optional.of(1), cycle.total(Instant.MAX));
  }

  @ParameterizedTest
  @ValueSource(strings = {"R/PT1H", "R/2026-01-31T10:30/PT1H",
      "R/2026-01-31T10:00/2026-01-31T11:00"})
  void theCycleWithoutAnEndHasNoTotalFromAStart(String written) {
    assertEquals(Optional.empty(), TimerCycle.of(written).total(START));
  }

  @Test
  void theFirstOccurrenceCanBeTheStartOfTheCount() {
    TimerCycle cycle = TimerCycle.of("R/2026-01-31T12:00/PT1H");

    assertEquals(Optional.of(START), cycle.next(START, 0));
  }

  @Test
  void theCycleThatEndedBeforeTheCountHasNoOccurrence() {
    TimerCycle byNumber = TimerCycle.of("R2/2026-01-01T00:00/P1D");
    TimerCycle byEnd = TimerCycle.of("R/P1D/2026-01-30T12:00");

    assertEquals(Optional.empty(), byNumber.next(START, 0));
    assertEquals(Optional.empty(), byEnd.next(START, 0));
  }

  @Test
  void theMonthlyCycleReturnsToTheDayItStartedOn() {
    assertEquals(
        lines("2026-02-28T12:00:00Z", "2026-03-31T12:00:00Z",
            "2026-04-30T12:00:00Z", "2026-05-31T12:00:00Z"),
        firstOf(TimerCycle.of("R/P1M"), START));
  }

  @Test
  void theYearlyCycleReturnsToTheLeapDay() {
    assertEquals(
        lines("2026-02-28T00:00:00Z", "2027-02-28T00:00:00Z",
            "2028-02-29T00:00:00Z", "2029-02-28T00:00:00Z"),
        firstOf(TimerCycle.of("R/2024-02-29T00:00/P1Y"), START));
  }

  @Test
  void theIntervalAddsTheCalendarAndTheClock() {
    assertEquals(
        lines("2026-03-01T14:00:00Z", "2026-04-02T16:00:00Z"),
        firstOf(TimerCycle.of("R2/P1M1DT2H"), START));
  }

  @Test
  void theCalendarIsTheOneOfTheZone() {
    String written = "R3/2026-03-07T09:00/P1D";

    assertEquals(
        lines("2026-03-07T14:00:00Z", "2026-03-08T13:00:00Z",
            "2026-03-09T13:00:00Z"),
        firstOf(TimerCycle.of(written, NEW_YORK), START));
    assertEquals(
        lines("2026-03-07T09:00:00Z", "2026-03-08T09:00:00Z",
            "2026-03-09T09:00:00Z"),
        firstOf(TimerCycle.of(written), START));
  }

  @Test
  void theOffsetOfTheStartWinsOverTheZone() {
    TimerCycle cycle = TimerCycle.of("R1/2026-03-07T09:00Z/P1D", NEW_YORK);

    assertEquals("2026-03-07T09:00:00Z", firstOf(cycle, START));
  }

  @Test
  void aStartFarInThePastDoesNotMoveTheOccurrences() {
    assertEquals(Optional.of(START),
        TimerCycle.of("R/0001-01-01T00:00/PT1M").next(START, 0));
    assertEquals(Optional.of(Instant.parse("2026-02-01T00:00:00Z")),
        TimerCycle.of("R/0001-01-01T00:00/P1M").next(START, 0));
  }

  @Test
  void theCalendarThatRunsOutEndsTheCycle() {
    TimerCycle cycle = TimerCycle.of("R/P999999Y");

    assertTrue(cycle.next(START, 0).isPresent());
    assertEquals(Optional.empty(), cycle.next(START, 5_000));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "R/PT1M", "R/PT60S", "R1/P1D", "R999999/P1W", "R3/P1Y2M3DT4H5M6S",
      "R/2026-12-25T10:00/PT1H", "R/PT1H/2026-12-25T10:00-03:00",
      "R/2026-12-25T10:00/2026-12-25T10:01"})
  void readsTheFormsOfTheStandard(String written) {
    assertTrue(TimerCycle.isCycle(written));
    assertNull(TimerCycle.problemOf(written));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {
      "PT1H", "R", "R3", "R/", "r/PT1H", "R-1/PT1H", "R1000000/PT1H",
      "R/1h", "R/PT1H/PT2H", "R3/2026-12-25T10:00",
      "R/2026-12-25/PT1H", "R/PT1H/2026-12-25", "R/PT1H/2026-12-25T10:00/P1D",
      "R/2026-12-25T10:00/1h", "R/2026-12-25T10:00/2026-12-25T09:59"})
  void refusesWhatIsNotACycle(String written) {
    assertEquals(TimerCycle.Problem.OUT_OF_FORM,
        TimerCycle.problemOf(written));
  }

  @ParameterizedTest
  @CsvSource({
      "R0/PT1H, NO_REPETITION", "R000/P1D, NO_REPETITION",
      "R0/PT1S, NO_REPETITION", "R/PT59S, TOO_SHORT",
      "R/PT59.999S, TOO_SHORT", "R3/PT0S, TOO_SHORT", "R/P0D, TOO_SHORT",
      "R/2026-12-25T10:00/2026-12-25T10:00, TOO_SHORT"})
  void refusesTheCycleThatNeverHappensAndTheOneTooShort(String written,
      TimerCycle.Problem problem) {
    assertFalse(TimerCycle.isCycle(written));
    assertEquals(problem, TimerCycle.problemOf(written));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT1H", "R0/PT1H", "R/PT1S"})
  void theTextWithAProblemDoesNotBecomeACycle(String written) {
    assertThrows(IllegalArgumentException.class,
        () -> TimerCycle.of(written));
  }
}
