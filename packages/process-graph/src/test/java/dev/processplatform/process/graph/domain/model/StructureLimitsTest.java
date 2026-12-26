package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StructureLimitsTest {

  @ParameterizedTest
  @ValueSource(strings = {"a", "valor_total", "_id", "item2", "Preco"})
  void acceptsLettersNumbersAndUnderscoreInTheName(String name) {
    assertTrue(StructureLimits.acceptsName(name));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "com espaço", "preço", "item-1", "a.b",
      "$id"})
  void refusesAnyOtherCharacterInTheName(String name) {
    assertFalse(StructureLimits.acceptsName(name));
  }

  @Test
  void acceptsANameUpToTheLimit() {
    assertTrue(
        StructureLimits.acceptsName("x".repeat(StructureLimits.MAX_NAME)));
    assertFalse(StructureLimits
        .acceptsName("x".repeat(StructureLimits.MAX_NAME + 1)));
  }

  @Test
  void acceptsOptionsUpToTheLimitInNumberAndSize() {
    String longest = "x".repeat(StructureLimits.MAX_OPTION);

    assertTrue(StructureLimits.acceptsOptions(List.of()));
    assertTrue(StructureLimits.acceptsOptions(
        Collections.nCopies(StructureLimits.MAX_OPTIONS, longest)));
    assertFalse(StructureLimits.acceptsOptions(
        Collections.nCopies(StructureLimits.MAX_OPTIONS + 1, "o")));
    assertFalse(StructureLimits.acceptsOptions(List.of(longest + "x")));
  }
}
