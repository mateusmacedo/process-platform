package dev.playground.board.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BoardErrorTest {

  @Test
  void carriesAStableCodeAndASafeMessage() {
    BoardError error = BoardError.notFound("Não encontrado");

    assertEquals(BoardError.Code.NOT_FOUND, error.code());
    assertEquals("not_found", error.code().value());
    assertEquals("Não encontrado", error.getMessage());
  }

  @Test
  void namesEachCodeAsTheBoundaryExpects() {
    assertEquals("invalid_input", BoardError.invalidInput("x").code().value());
    assertEquals("forbidden", BoardError.forbidden("x").code().value());
    assertEquals("conflict", BoardError.conflict("x").code().value());
  }
}
