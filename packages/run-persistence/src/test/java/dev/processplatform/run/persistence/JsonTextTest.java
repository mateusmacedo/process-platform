package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class JsonTextTest {

  @Test
  void refusesAValueWithoutJsonShape() {
    Object shapeless = new Object();

    assertThrows(IllegalStateException.class,
        () -> JsonText.write(shapeless));
  }

  @Test
  void refusesTextStoredOutsideJson() {
    assertThrows(IllegalStateException.class,
        () -> JsonText.read("{", RunParts.ClosingEntry.class));
  }
}
