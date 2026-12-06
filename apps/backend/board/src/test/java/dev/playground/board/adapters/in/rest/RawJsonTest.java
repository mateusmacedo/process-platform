package dev.playground.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.LegacyField;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RawJsonTest {

  @Test
  void readsTheStoredTextAsTheSameJsonValue() {
    String stored = "{\"valor\":1500.25,\"itens\":[1,2],\"ok\":true}";

    assertEquals(stored, RawJson.read(stored).toString());
    assertNull(RawJson.readOrNull(Optional.empty()));
  }

  @Test
  void failsOnStoredTextThatIsNotJson() {
    assertThrows(IllegalStateException.class, () -> RawJson.read("{nao"));
  }

  @Test
  void refusesAMissingValue() {
    BoardError error = assertThrows(BoardError.class,
        () -> RawJson.legacyValue(LegacyField.PROCESS, null));

    assertEquals(Code.INVALID_INPUT, error.code());
  }
}
