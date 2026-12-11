package dev.playground.task.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TableNameTest {

  @Test
  void keepsTheNameOfTheTable() {
    assertEquals("playground-local-task",
        new TableName("playground-local-task").value());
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
