package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LegacyFieldsTest {

  private static String jsonOfBytes(int bytes) {
    String prefix = "{\"run\":\"";
    String suffix = "\"}";
    return prefix + "x".repeat(bytes - prefix.length() - suffix.length())
        + suffix;
  }

  @Test
  void acceptsAValueUpToTheCapOfEachField() {
    for (LegacyField field : LegacyField.values()) {
      String atCap = jsonOfBytes(field.maxBytes());

      assertEquals(atCap, new LegacyValue(field, atCap).json());
    }
  }

  @Test
  void refusesAValueAboveTheCapAsTooLarge() {
    for (LegacyField field : LegacyField.values()) {
      String above = jsonOfBytes(field.maxBytes() + 1);

      BoardError error = assertThrows(BoardError.class,
          () -> new LegacyValue(field, above));

      assertEquals(Code.LEGACY_FIELD_TOO_LARGE, error.code());
      assertEquals("O campo " + field.jsonName() + " tem no máximo "
          + field.maxBytes() / 1024 + " KB.", error.getMessage());
    }
  }

  @Test
  void countsTheBytesOfTheTextInUtf8() {
    String accents = "{\"a\":\"" + "é".repeat(2048) + "\"}";

    BoardError error = assertThrows(BoardError.class,
        () -> new LegacyValue(LegacyField.STEP_OF, accents));

    assertEquals(Code.LEGACY_FIELD_TOO_LARGE, error.code());
  }

  @Test
  void refusesABlankValue() {
    BoardError error = assertThrows(BoardError.class,
        () -> new LegacyValue(LegacyField.PROCESS, " "));

    assertEquals(Code.INVALID_INPUT, error.code());
  }

  @Test
  void keepsAndRemovesTheValueOfEachField() {
    LegacyFields stored = LegacyFields.none()
        .with(new LegacyValue(LegacyField.PROCESS, "{\"status\":\"running\"}"))
        .with(new LegacyValue(LegacyField.STEP_OF, "{\"cardId\":\"c-1\"}"));

    LegacyFields without = stored.without(LegacyField.PROCESS);

    assertEquals(Optional.of("{\"status\":\"running\"}"),
        stored.value(LegacyField.PROCESS));
    assertEquals(Optional.empty(), without.value(LegacyField.PROCESS));
    assertEquals(Optional.of("{\"cardId\":\"c-1\"}"),
        without.value(LegacyField.STEP_OF));
    assertEquals(Optional.empty(), LegacyFields.none()
        .value(LegacyField.BINDINGS));
  }

  @Test
  void namesEachFieldAsTheContractAndTheOwner() {
    assertEquals("legacyProcess", LegacyField.PROCESS.jsonName());
    assertEquals("legacyStepOf", LegacyField.STEP_OF.jsonName());
    assertEquals("legacyBindings", LegacyField.BINDINGS.jsonName());
    assertEquals(131_072, LegacyField.PROCESS.maxBytes());
    assertEquals(4_096, LegacyField.STEP_OF.maxBytes());
    assertEquals(262_144, LegacyField.BINDINGS.maxBytes());
    assertSame(LegacyField.Owner.CARD, LegacyField.STEP_OF.owner());
    assertSame(LegacyField.Owner.BOARD, LegacyField.BINDINGS.owner());
  }
}
