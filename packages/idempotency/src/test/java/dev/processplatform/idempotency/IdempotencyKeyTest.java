package dev.processplatform.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class IdempotencyKeyTest {

  @Test
  void refusesAMissingKey() {
    assertInvalid(null);
  }

  @Test
  void refusesAnEmptyKey() {
    assertInvalid("");
  }

  @Test
  void refusesAKeyLongerThan128Characters() {
    assertInvalid("k".repeat(129));
  }

  @Test
  void refusesAKeyWithASpace() {
    assertInvalid("two words");
  }

  @Test
  void refusesAKeyOutsideVisibleAscii() {
    assertInvalid("chave-é");
    assertInvalid("line\nbreak");
  }

  @Test
  void acceptsKeysFrom1To128VisibleCharacters() {
    assertEquals("k", new IdempotencyKey("k").value());
    assertEquals(128, new IdempotencyKey("~".repeat(128)).value().length());
  }

  private static void assertInvalid(String value) {
    IdempotencyRefusal refusal = assertThrows(IdempotencyRefusal.class,
        () -> new IdempotencyKey(value));
    assertEquals(IdempotencyRefusal.Code.INVALID_KEY, refusal.code());
  }
}
