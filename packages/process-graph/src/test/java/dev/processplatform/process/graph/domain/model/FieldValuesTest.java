package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class FieldValuesTest {

  @Test
  void acceptsAWholeDurationFromOneTo999InAKnownUnit() {
    assertTrue(new Duration(1, "minutes").isValid());
    assertTrue(new Duration(999, "weeks").isValid());
  }

  @ParameterizedTest
  @CsvSource({"0,hours", "1000,days", "1.5,hours", "2,years", "NaN,hours",
      "Infinity,hours"})
  void refusesADurationOutOfTheRule(double amount, String unit) {
    assertFalse(new Duration(amount, unit).isValid());
  }

  @ParameterizedTest
  @ValueSource(strings = {"00:00", "09:30", "23:59"})
  void acceptsATimeOfDay(String time) {
    assertTrue(CalendarText.isTime(time));
  }

  @ParameterizedTest
  @ValueSource(strings = {"24:00", "9:30", "09:60", ""})
  void refusesATimeOutOfTheFormat(String time) {
    assertFalse(CalendarText.isTime(time));
  }

  @Test
  void refusesAMissingTimeDateOrDateTime() {
    assertFalse(CalendarText.isTime(null));
    assertFalse(CalendarText.isDate(null));
    assertFalse(CalendarText.isDateTime(null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"2026-02-31", "2026-13-01", "2026-00-10",
      "2026-1-1", "0050-01-01"})
  void refusesADateThatIsNotOnTheCalendarOrTheEditorRefuses(String date) {
    assertFalse(CalendarText.isDate(date));
  }

  @Test
  void acceptsARealDate() {
    assertTrue(CalendarText.isDate("2028-02-29"));
  }

  @ParameterizedTest
  @CsvSource({"2026-12-08T10:00,true", "2026-12-08T10:00T,true",
      "2026-12-08,false", "2026-12-08T25:00,false", "2026-02-31T10:00,false"})
  void readsALocalDateAndTimeAsTheEditorSplitsIt(String value,
      boolean valid) {
    assertEquals(valid, CalendarText.isDateTime(value));
  }

  @ParameterizedTest
  @CsvSource({"2026-12-08T10:00-03:00,2026-12-08T13:00:00Z",
      "2026-12-08T10:00+05:30,2026-12-08T04:30:00Z",
      "2026-12-08T10:00-00:30,2026-12-08T10:30:00Z",
      "2026-12-08T10:00+18:00,2026-12-07T16:00:00Z"})
  void readsTheMomentWithTheOffsetExactly(String value, String instant) {
    assertTrue(CalendarText.hasOffset(value));
    assertTrue(CalendarText.isMoment(value));
    assertEquals(Instant.parse(instant), CalendarText.momentOf(value));
  }

  @ParameterizedTest
  @CsvSource({"2026-12-08T10:00,2026-12-08T10:00:00Z",
      "2026-12-08T10:00T,2026-12-08T10:00:00Z"})
  void readsTheMomentWithoutTheOffsetInUtc(String value, String instant) {
    assertFalse(CalendarText.hasOffset(value));
    assertTrue(CalendarText.isMoment(value));
    assertEquals(Instant.parse(instant), CalendarText.momentOf(value));
  }

  @ParameterizedTest
  @ValueSource(strings = {"2026-12-08T10:00+19:00", "2026-12-08T10:00+18:01",
      "2026-12-08T10:00-03", "2026-12-08T10:00+3:00", "2026-12-08T10:00Z",
      "2026-12-08T10:00+03:60", "2026-02-31T10:00-03:00", "2026-12-08",
      "amanhã"})
  void refusesAMomentOutOfTheForm(String value) {
    assertFalse(CalendarText.hasOffset(value));
    assertFalse(CalendarText.isMoment(value));
    assertNull(CalendarText.momentOf(value));
  }

  @Test
  void refusesAMissingMoment() {
    assertFalse(CalendarText.hasOffset(null));
    assertNull(CalendarText.momentOf(null));
  }

  @Test
  void acceptsEachRecurrenceWithTheDataItAsks() {
    assertTrue(new Schedule("once", "09:00", "2026-12-08", null, null, false)
        .isValid());
    assertTrue(new Schedule("daily", "09:00", null, null, null, false)
        .isValid());
    assertTrue(new Schedule("weekly", "09:00", null, 6.0, null, false)
        .isValid());
    assertTrue(new Schedule("monthly", "09:00", null, null, 28.0, false)
        .isValid());
    assertTrue(new Schedule("monthly", "09:00", null, null, null, true)
        .isValid());
  }

  @Test
  void refusesAScheduleWithoutWhatTheRecurrenceAsks() {
    assertFalse(new Schedule("once", "09:00", "2026-02-31", null, null,
        false).isValid());
    assertFalse(new Schedule("weekly", "09:00", null, 7.0, null, false)
        .isValid());
    assertFalse(new Schedule("monthly", "09:00", null, null, 29.0, false)
        .isValid());
    assertFalse(new Schedule("yearly", "09:00", null, null, null, false)
        .isValid());
    assertFalse(new Schedule(null, "09:00", null, null, null, false)
        .isValid());
    assertFalse(new Schedule("daily", "9h", null, null, null, false)
        .isValid());
  }

  @Test
  void namesAFieldByItsLabelOrByItsPosition() {
    assertEquals("Valor", StepField.of("f", " Valor ", "text").nameAt(1));
    assertEquals("Campo 3", StepField.of("f", "  ", "text").nameAt(3));
  }

  @Test
  void aListLacksOptionsWhenNoneIsWritten() {
    StepField list = StepField.of("f", "Tipo", StepField.CHOICE);

    assertTrue(list.lacksOptions());
    assertTrue(list.withOptions(List.of(" ", "")).lacksOptions());
    assertFalse(list.withOptions(List.of("", "A")).lacksOptions());
    assertFalse(StepField.of("f", "Nome", "text").lacksOptions());
  }

  @Test
  void stepFieldKeepsKeyAndInitialValue() {
    StepField field = StepField.of("f", "Valor", "number").withKey("valor")
        .withInitial("1.0");

    assertEquals("valor", field.key());
    assertEquals("1.0", field.initial());
  }

  @Test
  void branchKeepsItsCondition() {
    Branch branch = Branch.named("b", "Alto").withCondition("x > 1.0");

    assertEquals(new Branch("b", "Alto", "x > 1.0", null), branch);
  }

  @Test
  void calledProcessPointsToItsVersion() {
    CalledProcess called = new CalledProcess("process-2", "Pagar", 3);

    assertEquals(new VersionRef("process-2", 3), called.ref());
  }

  @Test
  void trimsAsTheEditorDoes() {
    assertEquals("a b", Names.trim(" \t a b﻿ "));
    assertEquals("", Names.trim("   "));
    assertTrue(Names.isBlank(null));
    assertTrue(Names.isBlank(" "));
    assertFalse(Names.isBlank(" x "));
    assertEquals("ação", Names.key(" AÇÃO "));
  }

  @Test
  void eachEnumNamesItsValueAsTheDocumentWrites() {
    assertEquals("events", NodeCategory.EVENTS.value());
    assertEquals("many", InputLimit.MANY.value());
    assertEquals("verdicts", OutputMode.VERDICTS.value());
    assertEquals("passes", OutputMode.PASSES.value());
    assertEquals("exhausted", PortMeaning.EXHAUSTED.value());
    assertEquals("number", FieldType.NUMBER.value());
    assertEquals("exception", PortMeaning.EXCEPTION.value());
    assertEquals("expected", Requirement.EXPECTED.value());
    assertEquals("step-fields", FieldType.STEP_FIELDS.value());
    assertEquals("assignee", FieldType.ASSIGNEE.value());
    assertEquals(Assignee.class, FieldType.ASSIGNEE.valueType());
  }

  @Test
  void listFieldTypesNameTheirItems() {
    assertTrue(FieldType.BRANCHES.isList());
    assertEquals(Branch.class, FieldType.BRANCHES.elementType());
    assertFalse(FieldType.TEXT.isList());
    assertEquals(String.class, FieldType.TEXT.valueType());
  }

  @Test
  void findsAFieldByTheNameTheDocumentWrites() {
    assertEquals(NodeField.DUE_IN, NodeField.fromJsonName("dueIn").get());
    assertTrue(NodeField.fromJsonName("position").isEmpty());
    assertEquals(List.of("email", "sms", "messaging-app", "in-app"),
        NodeField.CHANNEL.options());
    assertEquals("Prazo de atendimento", NodeField.DUE_IN.label());
    assertEquals(FieldType.DURATION, NodeField.DUE_IN.type());
    assertEquals(NodeField.ASSIGNEE, NodeField.fromJsonName("assignee")
        .get());
    assertEquals("Responsável", NodeField.ASSIGNEE.label());
    assertEquals("responsável", NodeField.ASSIGNEE.changeText());
    assertEquals(FieldType.ACTIVITY_REFERENCE,
        NodeField.fromJsonName("activityType").get().type());
    assertEquals("connection-reference", NodeField.CONNECTION_ID.type()
        .value());
    assertEquals(FieldType.DATA_MAPPINGS,
        NodeField.fromJsonName("inputMappings").get().type());
    assertEquals("Entrada da atividade", NodeField.INPUT_MAPPINGS.label());
    assertEquals("message-reference",
        NodeField.fromJsonName("messageRef").get().type().value());
    assertEquals(NodeField.OUTPUT_KEY,
        NodeField.fromJsonName("outputKey").get());
  }

  @Test
  void everyNodeKindHasItsWrittenNameAndLabel() {
    assertEquals(22, NodeKind.values().length);
    assertEquals("Para cada", NodeKind.FOR_EACH.label());
    assertEquals(NodeKind.HUMAN_TASK, NodeKind.fromValue("human-task").get());
    assertEquals("Tarefa humana", NodeKind.HUMAN_TASK.label());
    assertEquals("Laço", NodeKind.LOOP.label());
    assertTrue(NodeKind.fromValue("mystery").isEmpty());
    assertEquals(NodeKind.TASK, NodeKind.of(null));
    assertEquals(NodeKind.TASK, NodeKind.of("mystery"));
    assertEquals(Arrays.asList(NodeKind.values()).size(),
        NodeTypes.all().size());
  }
}
