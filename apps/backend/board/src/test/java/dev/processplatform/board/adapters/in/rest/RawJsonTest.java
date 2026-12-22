package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class RawJsonTest {

  @Test
  void readsTheStoredTextAsTheSameJsonValue() {
    String stored = "{\"valor\":1500.25,\"itens\":[1,2],\"ok\":true}";

    assertEquals(stored, RawJson.read(stored).toString());
  }

  @Test
  void failsOnStoredTextThatIsNotJson() {
    assertThrows(IllegalStateException.class, () -> RawJson.read("{nao"));
  }
}
