package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.choice;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.list;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class RunFieldValuesTest {

  private static final String IS_COMPANY = "formulario.tipo == \"PJ\"";

  @Test
  void acceptsEachTypeAndShowsItAsTheTrailDoes() {
    List<StepField> fields = List.of(field("t", "text"),
        field("l", "long-text"), field("n", "number"), field("d", "date"),
        choice("c", "Sim", "Não"), field("b", "checkbox"),
        field("u", "checkbox"));
    Map<String, Object> values = new HashMap<>(Map.of("t", " a ", "l", "b",
        "n", "-1.5e2", "d", "2024-02-29", "c", "Não", "b", true, "u", false,
        "extra", "ignorado"));

    RunFieldValues.Check check = check(fields, values);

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

    RunFieldValues.Check check = check(fields, values);

    assertEquals(List.of("Campo n1", "Campo n2", "Campo d1", "Campo d2",
        "Campo c", "Campo b", "Campo t", "Campo x"), check.invalid());
  }

  @Test
  void acceptsANumberGivenAsNumber() {
    RunFieldValues.Check check = check(List.of(field("n", "number")),
        Map.of("n", 1500));

    assertEquals(List.of(entry("n", "1500")), check.entries());
    assertEquals(Map.of("n", 1500.0), check.data());
  }

  @Test
  void blankAndUncheckedRequiredFieldsAreMissing() {
    List<StepField> fields = List.of(required("t", "text"),
        required("b", "checkbox"), required("a", "number"),
        field("o", "text"));

    RunFieldValues.Check check = check(fields,
        Map.of("t", "   ", "b", false));

    assertEquals(List.of("Campo t", "Campo b", "Campo a"), check.missing());
    assertEquals(Map.of(), check.data());
  }

  @Test
  void anOptionalFieldWithoutValueIsLeftOut() {
    StepField listWithoutOptions = new StepField("c", "Lista",
        StepField.CHOICE, false, null, null, null);

    RunFieldValues.Check check = check(
        List.of(field("b", "checkbox"), listWithoutOptions),
        Map.of("c", "A"));

    assertEquals(List.of(), check.entries());
    assertEquals(List.of("Lista"), check.invalid());
  }

  @Test
  void acceptsAListOfEachItemTypeAndShowsTheItemsTogether() {
    List<StepField> fields = List.of(list("t", "text"), list("n", "number"),
        list("d", "date"));
    Map<String, Object> values = Map.of("t", List.of(" a ", "b"), "n",
        List.of(1500, "2.5"), "d", List.of("2024-02-29", "2026-12-12"));

    RunFieldValues.Check check = check(fields, values);

    assertTrue(check.ok());
    assertEquals(List.of(entry("t", "a, b"), entry("n", "1500, 2.5"),
        entry("d", "29/02/2024, 12/12/2026")), check.entries());
    assertEquals(Map.of("t", List.of("a", "b"), "n", List.of(1500.0, 2.5),
        "d", List.of("2024-02-29", "2026-12-12")), check.data());
  }

  @Test
  void anEmptyListCountsAsWithoutValue() {
    StepField required = new StepField("r", "Campo r", StepField.LIST, true,
        null, null, null, "text");
    List<StepField> fields = List.of(required, list("o", "number"));

    RunFieldValues.Check check = check(fields,
        Map.of("r", List.of(), "o", List.of()));

    assertEquals(List.of("Campo r"), check.missing());
    assertEquals(List.of(), check.invalid());
    assertEquals(Map.of(), check.data());
  }

  @Test
  void refusesAListWithAnItemOutsideTheType() {
    List<StepField> fields = List.of(list("t", "text"), list("n", "number"),
        list("d", "date"), list("x", "date"), list("s", "text"),
        list("z", "number"));
    Map<String, Object> values = new HashMap<>();
    values.put("t", List.of("a", " "));
    values.put("n", List.of(1, "um"));
    values.put("d", List.of("2023-02-29"));
    values.put("x", List.of(20261212));
    values.put("s", "a");
    values.put("z", Collections.singletonList(null));

    RunFieldValues.Check check = check(fields, values);

    assertEquals(List.of("Campo t", "Campo n", "Campo d", "Campo x",
        "Campo s", "Campo z"), check.invalid());
  }

  @Test
  void refusesAListLongerThanTheLimit() {
    List<Object> items = new ArrayList<>(
        Collections.nCopies(StepField.MAX_ITEMS, "a"));
    Map<String, Object> full = Map.of("t", List.copyOf(items));
    items.add("a");
    Map<String, Object> over = Map.of("t", items);
    List<StepField> fields = List.of(list("t", "text"));

    assertTrue(check(fields, full).ok());
    assertEquals(List.of("Campo t"),
        check(fields, over).invalid());
  }

  @Test
  void refusesTheValueOfAListWithoutAKnownItemType() {
    List<StepField> fields = List.of(field("a", StepField.LIST),
        list("b", "color"));

    RunFieldValues.Check check = check(fields,
        Map.of("a", List.of("x"), "b", List.of("x")));

    assertEquals(List.of("Campo a", "Campo b"), check.invalid());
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

  @Test
  void aHiddenFieldIsNeitherChargedNorKeptNorRefused() {
    StepField hidden = required("cnpj", "text").withVisibleWhen(IS_COMPANY);
    StepField hiddenNumber = field("valor", "number")
        .withVisibleWhen(IS_COMPANY);
    List<StepField> fields = List.of(choice("tipo", "PF", "PJ"), hidden,
        hiddenNumber);

    RunFieldValues.Check check = check(fields,
        Map.of("tipo", "PF", "valor", "dez"));

    assertTrue(check.ok());
    assertEquals(List.of(entry("tipo", "PF")), check.entries());
    assertEquals(Map.of("tipo", "PF"), check.data());
  }

  @Test
  void aFieldThatTheRuleShowsIsCheckedAsAnyOther() {
    List<StepField> fields = List.of(choice("tipo", "PF", "PJ"),
        required("cnpj", "text").withVisibleWhen(IS_COMPANY),
        field("valor", "number").withVisibleWhen(IS_COMPANY));

    RunFieldValues.Check check = check(fields,
        Map.of("tipo", "PJ", "valor", "dez"));

    assertEquals(List.of("Campo cnpj"), check.missing());
    assertEquals(List.of("Campo valor"), check.invalid());
  }

  private static RunFieldValues.Check check(List<StepField> fields,
      Map<String, Object> values) {
    ScriptedExpressions engine = new ScriptedExpressions().computing(
        IS_COMPANY, scope -> new ExpressionEngine.Evaluated(
            "PJ".equals(scope.form().get("tipo"))));
    return RunFieldValues.check(fields, values, engine);
  }

  private static RunEffect.Entry entry(String id, String text) {
    return new RunEffect.Entry("Campo " + id, text);
  }
}
