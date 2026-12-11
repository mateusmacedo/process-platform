package dev.playground.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TableNameTest {

  @Test
  void keepsTheNameOfTheTable() {
    assertEquals("playground-local-run",
        new TableName("playground-local-run").value());
  }

  @Test
  void refusesABlankName() {
    assertThrows(IllegalArgumentException.class, () -> new TableName(" "));
  }

  @Test
  void refusesAMissingName() {
    assertThrows(NullPointerException.class, () -> new TableName(null));
  }
}
