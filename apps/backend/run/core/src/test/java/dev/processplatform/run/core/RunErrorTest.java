package dev.processplatform.run.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RunErrorTest {

  @Test
  void carriesAStableCodeAndASafeMessage() {
    RunError error = RunError.notFound("Não encontrado");

    assertEquals(RunError.Code.NOT_FOUND, error.code());
    assertEquals("not_found", error.code().value());
    assertEquals("Não encontrado", error.getMessage());
  }

  @Test
  void namesEachCodeAsTheBoundaryExpects() {
    assertEquals("invalid_input", RunError.invalidInput("x").code().value());
    assertEquals("forbidden", RunError.forbidden("x").code().value());
    assertEquals("conflict", RunError.conflict("x").code().value());
    assertEquals("run_closed", RunError.runClosed("x").code().value());
    assertEquals("run_paused", RunError.runPaused("x").code().value());
    assertEquals("run_not_paused",
        RunError.runNotPaused("x").code().value());
    assertEquals("activation_not_waiting",
        RunError.activationNotWaiting("x").code().value());
    assertEquals("incident_resolved",
        RunError.incidentResolved("x").code().value());
    assertEquals("resolution_not_allowed",
        RunError.resolutionNotAllowed("x").code().value());
    assertEquals("run_is_child", RunError.runIsChild("x").code().value());
    assertEquals("idempotency_key_reused",
        RunError.idempotencyKeyReused("x").code().value());
  }
}
