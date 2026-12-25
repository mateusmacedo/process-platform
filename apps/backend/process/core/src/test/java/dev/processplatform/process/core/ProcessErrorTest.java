package dev.processplatform.process.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.ValidationIssue;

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
    assertEquals("connection_not_found",
        ProcessError.connectionNotFound("x").code().value());
    assertEquals("connection_name_taken",
        ProcessError.connectionNameTaken("x").code().value());
    assertEquals("connection_in_use",
        ProcessError.connectionInUse("x").code().value());
    assertEquals("partner_in_use",
        ProcessError.partnerInUse("x").code().value());
    assertEquals("invalid_destination",
        ProcessError.invalidDestination("x").code().value());
  }

  @Test
  void carriesTheGraphIssuesOnlyInTheInvalidGraphError() {
    ValidationIssue issue = ValidationIssue.ofProcess("missing-end",
        "Falta o Fim");

    assertEquals(List.of(issue),
        ProcessError.invalidGraph("x", List.of(issue)).issues());
    assertEquals(List.of(), ProcessError.conflict("x").issues());
  }

  @Test
  void carriesTheRefusedFieldsOnlyWhenTheInputErrorPointsThem() {
    ProcessError.FieldRefusal refusal = new ProcessError.FieldRefusal(
        "secret", "Informe o segredo.");

    ProcessError pointed = ProcessError.invalidInput("Informe o segredo.",
        List.of(refusal));

    assertEquals(ProcessError.Code.INVALID_INPUT, pointed.code());
    assertEquals(List.of(refusal), pointed.fields());
    assertEquals(List.of(), pointed.issues());
    assertEquals(List.of(), ProcessError.invalidInput("x").fields());
    assertEquals(List.of(), ProcessError.invalidGraph("x", List.of()).fields());
  }
}
