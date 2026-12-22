package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

class CardFieldValuesTest {

  private static final CardFields ORDER = new CardFields(List.of(
      new CardField("invoice", "Nota", CardFieldKind.TEXT, List.of(),
          Optional.empty(), true),
      new CardField("amount", "Valor", CardFieldKind.NUMBER, List.of(),
          Optional.empty(), false)));

  @Test
  void keepsTheSameNumberWhateverTheScale() {
    CardFieldValues values = new CardFieldValues(Map.of("a", 10, "b",
        new BigDecimal("10.50"), "c", new BigDecimal("1E+1"), "d", 0.25));

    assertEquals(Map.of("a", new BigDecimal("10"), "b", new BigDecimal("10.5"),
        "c", new BigDecimal("10"), "d", new BigDecimal("0.25")),
        values.values());
  }

  @Test
  void keepsTextsAndBooleansAsTheyCome() {
    CardFieldValues values = new CardFieldValues(
        Map.of("invoice", "NF-1", "paid", true));

    assertEquals(Map.of("invoice", "NF-1", "paid", true), values.values());
    assertFalse(values.isEmpty());
    assertTrue(CardFieldValues.none().isEmpty());
  }

  @Test
  void refusesNullsAndValuesOutsideTheSlice() {
    Map<String, Object> withNull = new HashMap<>();
    withNull.put("invoice", null);
    Map<String, Object> withList = Map.of("items", List.of("a"));

    assertThrows(NullPointerException.class,
        () -> new CardFieldValues(withNull));
    assertThrows(IllegalArgumentException.class,
        () -> new CardFieldValues(withList));
  }

  @Test
  void keepsOnlyTheValuesOfTheFieldsOfTheType() {
    CardFieldValues values = new CardFieldValues(
        Map.of("invoice", "NF-1", "gone", "x"));

    assertEquals(new CardFieldValues(Map.of("invoice", "NF-1")),
        values.restrictedTo(ORDER));
  }

  @Test
  void namesTheFieldsThatGainedLostOrChangedTheirValue() {
    CardFieldValues before = new CardFieldValues(
        Map.of("invoice", "NF-1", "amount", 10, "gone", "x"));
    CardFieldValues after = new CardFieldValues(
        Map.of("invoice", "NF-1", "amount", new BigDecimal("12.5"), "new",
            true));

    assertEquals(List.of("amount", "gone", "new"), after.changedFrom(before));
    assertEquals(List.of(), before.changedFrom(before));
  }

  @Test
  void appliesTheChangesOverTheCurrentValues() {
    CardFieldValues current = new CardFieldValues(
        Map.of("invoice", "NF-1", "amount", 10));
    CardFieldChanges changes = new CardFieldChanges(
        Map.of("invoice", "NF-2", "urgency", "alta"), Set.of("amount"));

    assertEquals(Map.of("invoice", "NF-2", "urgency", "alta"),
        changes.applyTo(current));
  }
}
