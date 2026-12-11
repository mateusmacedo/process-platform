package dev.playground.process.graph.domain.model;

import static dev.playground.process.graph.domain.model.RunGraphs.choice;
import static dev.playground.process.graph.domain.model.RunGraphs.field;
import static dev.playground.process.graph.domain.model.RunGraphs.required;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RunFieldValuesTest {

  @Test
  void acceptsEachTypeAndShowsItAsTheTrailDoes() {
    List<StepField> fields = List.of(field("t", "text"),
        field("l", "long-text"), field("n", "number"), field("d", "date"),
        choice("c", "Sim", "Não"), field("b", "checkbox"),
        field("u", "checkbox"));
    Map<String, Object> values = new HashMap<>(Map.of("t", " a ", "l", "b",
        "n", "-1.5e2", "d", "2024-02-29", "c", "Não", "b", true, "u", false,
        "extra", "ignorado"));

    RunFieldValues.Check check = RunFieldValues.check(fields, values);

    assertTrue(check.ok());
    assertEquals(List.of(entry("t", "a"), entry("l", "b"),
        entry("n", "-1.5e2"), entry("d", "29/02/2024"), entry("c", "Não"),
        entry("b", "Sim"), entry("u", "Não")), check.entries());
    assertEquals(Map.of("t", "a", "l", "b", "n", -150.0, "d", "2024-02-29",
        "c", "Não", "b", true, "u", false), check.data());
  }

  @Test
  void refusesValuesOutsideTheType() {
    List<StepField> fields = List.of(field("n1", "number"),
        field("n2", "number"), field("d1", "date"), field("d2", "date"),
        choice("c", "Sim"), field("b", "checkbox"), field("t", "text"),
        field("x", "number"));
    Map<String, Object> values = new HashMap<>();
    values.put("n1", "0x10");
    values.put("n2", Double.POSITIVE_INFINITY);
    values.put("d1", "2023-02-29");
    values.put("d2", "29/02/2024");
    values.put("c", "Talvez");
    values.put("b", "true");
    values.put("t", 3);
    values.put("x", null);

    RunFieldValues.Check check = RunFieldValues.check(fields, values);

    assertEquals(List.of("Campo n1", "Campo n2", "Campo d1", "Campo d2",
        "Campo c", "Campo b", "Campo t", "Campo x"), check.invalid());
  }

  @Test
  void acceptsANumberGivenAsNumber() {
    RunFieldValues.Check check = RunFieldValues
        .check(List.of(field("n", "number")), Map.of("n", 1500));

    assertEquals(List.of(entry("n", "1500")), check.entries());
    assertEquals(Map.of("n", 1500.0), check.data());
  }

  @Test
  void blankAndUncheckedRequiredFieldsAreMissing() {
    List<StepField> fields = List.of(required("t", "text"),
        required("b", "checkbox"), required("a", "number"),
        field("o", "text"));

    RunFieldValues.Check check = RunFieldValues.check(fields,
        Map.of("t", "   ", "b", false));

    assertEquals(List.of("Campo t", "Campo b", "Campo a"), check.missing());
    assertEquals(Map.of(), check.data());
  }

  @Test
  void anOptionalFieldWithoutValueIsLeftOut() {
    StepField listWithoutOptions = new StepField("c", "Lista",
        StepField.CHOICE, false, null, null, null);

    RunFieldValues.Check check = RunFieldValues.check(
        List.of(field("b", "checkbox"), listWithoutOptions),
        Map.of("c", "A"));

    assertEquals(List.of(), check.entries());
    assertEquals(List.of("Lista"), check.invalid());
  }

  @Test
  void readsTheNumbersTheTypeAccepts() {
    assertTrue(RunFieldValues.isNumber("10"));
    assertTrue(RunFieldValues.isNumber(".5"));
    assertTrue(RunFieldValues.isNumber("5."));
    assertTrue(RunFieldValues.isNumber("+1E3"));
    assertFalse(RunFieldValues.isNumber("1e400"));
    assertFalse(RunFieldValues.isNumber("1_000"));
  }

  private static RunEffect.Entry entry(String id, String text) {
    return new RunEffect.Entry("Campo " + id, text);
  }
}
