package dev.playground.process.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.process.core.domain.model.ValidationIssue;
import java.util.List;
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
    assertEquals("name_taken", ProcessError.nameTaken("x").code().value());
    assertEquals("precondition_failed",
        ProcessError.preconditionFailed("x").code().value());
    assertEquals("revision_already_published",
        ProcessError.revisionAlreadyPublished("x").code().value());
    assertEquals("precondition_required",
        ProcessError.preconditionRequired("x").code().value());
    assertEquals("idempotency_key_reused",
        ProcessError.idempotencyKeyReused("x").code().value());
    assertEquals("invalid_graph",
        ProcessError.invalidGraph("x", List.of()).code().value());
  }

  @Test
  void carriesTheGraphIssuesOnlyInTheInvalidGraphError() {
    ValidationIssue issue = ValidationIssue.ofProcess("missing-end",
        "Falta o Fim");

    assertEquals(List.of(issue),
        ProcessError.invalidGraph("x", List.of(issue)).issues());
    assertEquals(List.of(), ProcessError.conflict("x").issues());
  }
}
