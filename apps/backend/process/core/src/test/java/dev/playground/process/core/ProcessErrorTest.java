package dev.playground.process.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ProcessErrorTest {

  @Test
  void carriesAStableCodeAndASafeMessage() {
    ProcessError error = ProcessError.notFound("Não encontrado");

    assertEquals(ProcessError.Code.NOT_FOUND, error.code());
    assertEquals("not_found", error.code().value());
    assertEquals("Não encontrado", error.getMessage());
  }

  @Test
  void namesEachCodeAsTheBoundaryExpects() {
    assertEquals("invalid_input",
        ProcessError.invalidInput("x").code().value());
    assertEquals("forbidden", ProcessError.forbidden("x").code().value());
    assertEquals("conflict", ProcessError.conflict("x").code().value());
  }
}
