package dev.processplatform.process.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ResourceNamesTest {

  @Test
  void keepsTheNameOfTheTable() {
    assertEquals("process-test", new TableName("process-test").value());
  }

  @Test
  void keepsTheNameOfTheBucket() {
    assertEquals("drafts", new DraftsBucket("drafts").value());
  }

  @Test
  void refusesABlankOrMissingName() {
    assertThrows(IllegalArgumentException.class, () -> new TableName(" "));
    assertThrows(NullPointerException.class, () -> new TableName(null));
    assertThrows(IllegalArgumentException.class,
        () -> new DraftsBucket(""));
    assertThrows(NullPointerException.class, () -> new DraftsBucket(null));
  }
}
