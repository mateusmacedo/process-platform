package dev.processplatform.integration.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.IntegrationError;

class SenderKeyTest {

  @Test
  void acceptsSixtyThreeVisibleCharacters() {
    String key = "k".repeat(SenderKey.MAX_LENGTH);

    assertEquals(key, new SenderKey(key).value());
  }

  @Test
  void refusesMoreThanSixtyThreeCharacters() {
    String key = "k".repeat(SenderKey.MAX_LENGTH + 1);

    IntegrationError error = assertThrows(IntegrationError.class,
        () -> new SenderKey(key));

    assertEquals(IntegrationError.Code.INVALID_INPUT, error.code());
  }

  @Test
  void refusesSpacesAndControlCharacters() {
    assertThrows(IntegrationError.class, () -> new SenderKey("pedido 1"));
    assertThrows(IntegrationError.class, () -> new SenderKey("pedido\n1"));
  }

  @Test
  void refusesEmpty() {
    assertThrows(IntegrationError.class, () -> new SenderKey(""));
    assertThrows(IntegrationError.class, () -> new SenderKey(null));
  }
}
