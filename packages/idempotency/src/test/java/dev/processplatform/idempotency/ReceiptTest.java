package dev.processplatform.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReceiptTest {

  @Test
  void givesBackTheStoredResult() {
    assertEquals("first result",
        new Receipt("hash", "first result").result(String.class));
  }
}
