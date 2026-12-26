package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.EventDefinition.TimerDefinition;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;

class StartScheduleTest {

  private static final String SAO_PAULO = "America/Sao_Paulo";
  private static final String NEW_YORK = "America/New_York";
  private static final String BY_DURATION = "O tempo do Início não pode ser uma "
      + "duração; use a data ou a repetição em ISO 8601.";
  private static final Instant ACTIVATED = Instant
      .parse("2026-03-02T12:00:00Z");

  private static StartSchedule schedule(TimerDefinition timer) {
    return StartSchedule.of(timer, new ScriptedExpressions()).schedule();
  }

  private static Optional<Instant> instant(String text) {
    return Optional.of(Instant.parse(text));
  }

  @Test
  void theDateOccursOnce() {
    StartSchedule schedule = schedule(
        TimerDefinition.at("d", "2026-03-05T09:00Z"));

    assertEquals(instant("2026-03-05T09:00:00Z"), schedule.next(ACTIVATED, 0));
    assertEquals(Optional.empty(), schedule.next(ACTIVATED, 1));
  }

  @Test
  void theDateThatHasPassedStillOccursOnce() {
    StartSchedule schedule = schedule(
        TimerDefinition.at("d", "2026-01-05T09:00Z"));

    assertEquals(instant("2026-01-05T09:00:00Z"), schedule.next(ACTIVATED, 0));
    assertEquals(Optional.empty(), schedule.next(ACTIVATED, 1));
  }

  @Test
  void theDateWithoutAnOffsetIsReadInTheZone() {
    StartSchedule schedule = schedule(
        TimerDefinition.at("d", "2026-03-05T09:00").in(SAO_PAULO));

    assertEquals(instant("2026-03-05T12:00:00Z"), schedule.next(ACTIVATED, 0));
  }

  @Test
  void withoutAZoneTheDateIsReadInUtc() {
    StartSchedule schedule = schedule(
        TimerDefinition.at("d", "2026-03-05T09:00"));

    assertEquals(instant("2026-03-05T09:00:00Z"), schedule.next(ACTIVATED, 0));
  }

  @Test
  void aDurationIsNotATimeOfTheStart() {
    StartSchedule.Reading reading = StartSchedule
        .of(TimerDefinition.after("d", "PT90M"), new ScriptedExpressions());

    assertNull(reading.schedule());
    assertEquals(BY_DURATION, reading.problem());
  }

  static Stream<TimerDefinition> timesThatResultInADuration() {
    return Stream.of(TimerDefinition.after("d", "prazo"),
        TimerDefinition.at("d", "prazo"),
        TimerDefinition.every("d", "prazo"));
  }

  @ParameterizedTest
  @MethodSource("timesThatResultInADuration")
  void theExpressionThatResultsInADurationIsRefusedWithoutItsValue(
      TimerDefinition timer) {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("prazo", "PT90M");

    StartSchedule.Reading reading = StartSchedule.of(timer, expressions);

    assertNull(reading.schedule());
    assertEquals(BY_DURATION, reading.problem());
  }

  @Test
  void theCycleGivesEachOccurrenceInOrder() {
    StartSchedule schedule = schedule(TimerDefinition.every("d", "R2/PT1H"));

    assertEquals(instant("2026-03-02T13:00:00Z"), schedule.next(ACTIVATED, 0));
    assertEquals(instant("2026-03-02T14:00:00Z"), schedule.next(ACTIVATED, 1));
    assertEquals(Optional.empty(), schedule.next(ACTIVATED, 2));
  }

  @Test
  void theCycleKeepsTheLocalTimeWhenTheClocksChange() {
    StartSchedule schedule = schedule(TimerDefinition
        .every("d", "R/2026-03-07T09:00/P1D").in(NEW_YORK));

    assertEquals(instant("2026-03-07T14:00:00Z"), schedule.next(ACTIVATED, 0));
    assertEquals(instant("2026-03-08T13:00:00Z"), schedule.next(ACTIVATED, 1));
  }

  @Test
  void theCycleThatEndedBeforeTheActivationDoesNotOccur() {
    StartSchedule schedule = schedule(
        TimerDefinition.every("d", "R2/2026-01-05T09:00/P1D"));

    assertEquals(Optional.empty(), schedule.next(ACTIVATED, 0));
  }

  @Test
  void theExpressionIsCalculatedWithoutAnyData() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .computing("abertura",
            scope -> new Evaluated(scope.steps().isEmpty()
                && scope.input().isEmpty() ? "2026-04-01T08:00Z" : "dados"));

    StartSchedule.Reading reading = StartSchedule
        .of(TimerDefinition.at("d", "abertura"), expressions);

    assertNull(reading.problem());
    assertEquals("2026-04-01T08:00Z", reading.schedule().timeDate());
  }

  @Test
  void saysWhyTheTimeCannotBeCalculated() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .failing("abertura", "Não há abertura.");

    StartSchedule.Reading reading = StartSchedule
        .of(TimerDefinition.at("d", "abertura"), expressions);

    assertNull(reading.schedule());
    assertEquals("Não há abertura.", reading.problem());
  }

  @Test
  void saysThatTheDefinitionHasNoTime() {
    StartSchedule.Reading reading = StartSchedule
        .of(TimerDefinition.at("d", " "), new ScriptedExpressions());

    assertEquals("O Início não diz a data nem a repetição.",
        reading.problem());
  }

  @Test
  void saysThatTheZoneDoesNotExist() {
    StartSchedule.Reading reading = StartSchedule.of(
        TimerDefinition.every("d", "R/P1D").in("Marte/Olympus"),
        new ScriptedExpressions());

    assertNull(reading.schedule());
    assertEquals("O fuso horário do Início não existe na base IANA.",
        reading.problem());
  }

  @Test
  void theBlankZoneIsTheSameAsNone() {
    assertNull(
        schedule(TimerDefinition.every("d", "R/P1D").in(" ")).timeZone());
  }

  @Test
  void onlyTheNamesOfTheIanaBaseAreZones() {
    assertTrue(StartSchedule.isTimeZone(null));
    assertTrue(StartSchedule.isTimeZone(SAO_PAULO));
    assertFalse(StartSchedule.isTimeZone("-03:00"));
  }

  @Test
  void refusesMoreThanOneTimeAndTheUnknownZone() {
    assertThrows(IllegalArgumentException.class,
        () -> new StartSchedule("2026-03-05T09:00Z", "R/P1D", null));
    assertThrows(IllegalArgumentException.class,
        () -> new StartSchedule(null, null, null));
    assertThrows(IllegalArgumentException.class,
        () -> new StartSchedule(null, "R/P1D", "Marte/Olympus"));
  }
}
