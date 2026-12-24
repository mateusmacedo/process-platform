package dev.processplatform.task.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class TaskErrorTest {

  @Test
  void carriesAStableCodeAndASafeMessage() {
    TaskError error = TaskError.notFound("Não encontrado");

    assertEquals(TaskError.Code.NOT_FOUND, error.code());
    assertEquals("not_found", error.code().value());
    assertEquals("Não encontrado", error.getMessage());
  }

  @Test
  void namesEachCodeAsTheBoundaryExpects() {
    assertEquals("invalid_input", TaskError.invalidInput("x").code().value());
    assertEquals("forbidden", TaskError.forbidden("x").code().value());
    assertEquals("conflict", TaskError.conflict("x").code().value());
    assertEquals("task_closed", TaskError.taskClosed("x").code().value());
    assertEquals("run_paused", TaskError.runPaused("x").code().value());
    assertEquals("idempotency_key_reused",
        TaskError.idempotencyKeyReused("x").code().value());
    assertEquals("not_eligible", TaskError.notEligible("x").code().value());
    assertEquals("not_assignee", TaskError.notAssignee("x").code().value());
    assertEquals("task_already_claimed",
        TaskError.taskAlreadyClaimed("x").code().value());
    assertEquals("task_expired", TaskError.taskExpired("x").code().value());
    assertEquals("task_superseded",
        TaskError.taskSuperseded("x").code().value());
    assertEquals("assignee_not_member",
        TaskError.assigneeNotMember("x", List.of()).code().value());
  }
}
