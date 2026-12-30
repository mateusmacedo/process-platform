package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class GroupSizeTest {

  private static final int QUOTES = 2;

  @Test
  void theLimitIsInclusiveAtOneHundredKibibytes() {
    String fits = "a".repeat(GroupSize.MAX_BYTES - QUOTES);

    assertFalse(GroupSize.exceeds(fits));
    assertTrue(GroupSize.exceeds(fits + "a"));
  }

  @Test
  void countsTheBytesOfTheWrittenJsonAndNotTheCharacters() {
    assertEquals(
        "{\"a\":[\"é\",\"b\"]}"
            .getBytes(java.nio.charset.StandardCharsets.UTF_8).length,
        GroupSize.bytesOf(Map.of("a", List.of("é", "b"))));
    assertEquals("\"\\\"\\\\\"".length(), GroupSize.bytesOf("\"\\"));
  }

  @Test
  void aLineBreakTakesTwoBytesAndAnotherControlTakesSix() {
    assertEquals("\"\\n\\t\"".length(), GroupSize.bytesOf("\n\t"));
    assertEquals(QUOTES + 6, GroupSize.bytesOf(String.valueOf((char) 1)));
  }

  @Test
  void findsOnlyTheGroupAboveTheLimit() {
    StepField list = StepField.of("f1", "Itens", StepField.LIST);
    StepField group = StepField.of("g", "Sócios", StepField.GROUP);
    String big = "a".repeat(GroupSize.MAX_BYTES);

    assertNull(GroupSize.firstOversized(List.of(list, group),
        Map.of("f1", List.of(big), "g", List.of(Map.of("s1", "b")))));
    assertSame(group, GroupSize.firstOversized(List.of(list, group),
        Map.of("g", List.of(Map.of("s1", big)))));
  }

  @Test
  void theAddressOfACellCountsRowsFromOne() {
    assertEquals("g/1/s1", CellAddress.of("g", 1, "s1"));
  }
}
