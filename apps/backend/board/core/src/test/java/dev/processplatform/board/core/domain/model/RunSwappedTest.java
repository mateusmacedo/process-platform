package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.CardFact.RunSwapped;

class RunSwappedTest {

  private static final Occurrence OCCURRENCE = new Occurrence("w-1", "card-1",
      "system", "2026-12-05T12:00:00Z");

  private static RunSwapped answer(String result, String reason) {
    return new RunSwapped(OCCURRENCE, "mig-1", "card-1", "run-1", "run-2",
        result, reason);
  }

  @Test
  void namesTheFactAsTheContractDoes() {
    assertEquals("card.run-swapped.v1", answer("swapped", null).type());
  }

  @Test
  void acceptsASwapWithoutReason() {
    assertEquals("swapped", answer("swapped", null).result());
  }

  @Test
  void acceptsARefusalWithItsReason() {
    assertEquals("delegated_step",
        answer("refused", "delegated_step").reason());
  }

  @Test
  void refusesASwapThatCarriesAReason() {
    assertThrows(IllegalArgumentException.class,
        () -> answer("swapped", "delegated_step"));
  }

  @Test
  void refusesARefusalWithoutReason() {
    assertThrows(IllegalArgumentException.class,
        () -> answer("refused", null));
  }
}
