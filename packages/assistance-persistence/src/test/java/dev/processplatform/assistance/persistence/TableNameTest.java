package dev.processplatform.assistance.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TableNameTest {

  @Test
  void keepsTheNameOfTheConfiguration() {
    assertEquals("assistance", new TableName("assistance").value());
  }

  @Test
  void refusesAnEmptyName() {
    assertThrows(IllegalArgumentException.class, () -> new TableName(" "));
    assertThrows(NullPointerException.class, () -> new TableName(null));
  }
}
