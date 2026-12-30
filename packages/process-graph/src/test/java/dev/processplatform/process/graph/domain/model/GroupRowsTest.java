package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.GroupFields.partners;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class GroupRowsTest {

  @Test
  void readsEveryRowByTheKeyOfEachSubfield() {
    GroupRows read = GroupRows.read(partners(), List.of(
        Map.of("s1", " Ana ", "s2", "60", "s3", "2024-03-01", "s4", "A",
            "s5", true, "other", "x"),
        Map.of("s1", "Bia", "s2", 40)));

    assertTrue(read.ok());
    assertEquals(List.of(
        Map.of("nome", "Ana", "parte", 60.0, "desde", "2024-03-01", "papel",
            "A", "assina", true),
        Map.of("nome", "Bia", "parte", 40.0, "assina", false)), read.rows());
    assertEquals(List.of("nome", "parte", "desde", "papel", "assina"),
        List.copyOf(read.rows().get(0).keySet()));
    assertEquals("Linha 1: Nome: Ana, Parte: 60, Desde: 01/03/2024, "
        + "Papel: A, Assina: Sim\nLinha 2: Nome: Bia, Parte: 40, "
        + "Assina: Não", read.text());
  }

  @Test
  void chargesTheGroupWithoutRowsOnlyWhenItIsRequired() {
    StepField optional = partners();
    StepField required = new StepField("g", "Sócios", StepField.GROUP, true,
        null, "socios", null, null, null, optional.fields());

    for (Object value : new Object[]{null, List.of()}) {
      assertTrue(GroupRows.read(optional, value).ok());
      assertEquals(List.of("Sócios"),
          GroupRows.read(required, value).missing());
    }
  }

  @Test
  void refusesWhatIsNotAListOfRows() {
    List<Object> tooMany = new ArrayList<>();
    for (int row = 0; row <= StepField.MAX_ROWS; row++) {
      tooMany.add(Map.of("s1", "Ana"));
    }

    for (Object value : new Object[]{"Ana", tooMany, List.of("Ana")}) {
      GroupRows read = GroupRows.read(partners(), value);

      assertEquals(List.of("Sócios"), read.invalid());
      assertEquals(List.of(), read.rows());
      assertEquals("", read.text());
    }
    assertTrue(GroupRows.read(partners(),
        tooMany.subList(0, StepField.MAX_ROWS)).ok());
  }

  @Test
  void refusesTheRowInWhichNothingWasFilled() {
    GroupRows read = GroupRows.read(partners(), List.of(Map.of("s1", "Ana"),
        Map.of(), Map.of("s1", " ", "s5", false, "other", "x")));

    assertEquals(List.of("Sócios, linha 2", "Sócios, linha 3"),
        read.invalid());
    assertEquals(List.of(), read.missing());
    assertEquals(List.of(), read.rows());
  }

  @Test
  void chargesTheRequiredSubfieldAndKeepsTheRowForTheRule() {
    GroupRows read = GroupRows.read(partners(), List.of(Map.of("s2", "1")));

    assertFalse(read.ok());
    assertEquals(List.of("Sócios, linha 1: Nome"), read.missing());
    assertEquals(List.of(Map.of("parte", 1.0, "assina", false)), read.rows());
  }

  @Test
  void refusesAValueOutOfTheTypeOfTheSubfield() {
    GroupRows read = GroupRows.read(partners(), List.of(
        Map.of("s1", "Ana", "s2", "muito", "s3", "2024-02-30", "s4", "Z",
            "s5", "sim")));

    assertEquals(List.of("Sócios, linha 1: Parte", "Sócios, linha 1: Desde",
        "Sócios, linha 1: Papel", "Sócios, linha 1: Assina"), read.invalid());
    assertEquals(List.of(), read.rows());
  }

  @Test
  void refusesATextLongerThanARowTakes() {
    String longest = "a".repeat(StepField.MAX_ROW_TEXT);

    GroupRows read = GroupRows.read(partners(), List.of(
        Map.of("s1", longest), Map.of("s1", longest + "a")));

    assertEquals(List.of("Sócios, linha 2: Nome"), read.invalid());
    assertEquals(List.of(), read.missing());
  }

  @Test
  void chargesTheRequiredCheckboxUntilItIsChecked() {
    StepField group = partners().withFields(List.of(
        StepField.of("s1", "Nome", "text"),
        new StepField("s5", "Aceito", "checkbox", true, null, null, null)));

    GroupRows read = GroupRows.read(group,
        List.of(Map.of("s1", "Ana", "s5", false)));

    assertEquals(List.of("Sócios, linha 1: Aceito"), read.missing());
    assertTrue(GroupRows
        .read(group, List.of(Map.of("s5", true))).ok());
  }

  @Test
  void ignoresTheSubfieldOfATypeThatARowDoesNotHold() {
    StepField group = partners().withFields(List.of(
        StepField.of("s1", "Nome", "text"),
        StepField.of("s2", "Outros", StepField.GROUP)));

    GroupRows read = GroupRows.read(group,
        List.of(Map.of("s1", "Ana", "s2", List.of("x"))));

    assertEquals(List.of(Map.of("s1", "Ana")), read.rows());
  }
}
