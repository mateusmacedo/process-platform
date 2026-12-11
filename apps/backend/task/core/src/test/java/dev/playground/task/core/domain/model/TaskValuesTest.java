package dev.playground.task.core.domain.model;

import static dev.playground.task.core.TaskSamples.ANA;
import static dev.playground.task.core.TaskSamples.RUN;
import static dev.playground.task.core.TaskSamples.TOKEN_1;
import static dev.playground.task.core.TaskSamples.WORKSPACE;
import static dev.playground.task.core.TaskSamples.assertRefused;
import static dev.playground.task.core.TaskSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.task.core.TaskError.Code;
import dev.playground.task.core.domain.model.TaskDecision.Action;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TaskValuesTest {

  private static final Occurrence AT = occurrence("system", "evt");

  @Test
  void identifiersRefuseEmptyValuesAndTheVersionStartsAtOne() {
    assertThrows(IllegalArgumentException.class, () -> new TaskId(""));
    assertThrows(NullPointerException.class, () -> new RunId(null));
    assertThrows(IllegalArgumentException.class,
        () -> new ProcessRef("p-1", 0));
    assertEquals(new TaskId("r-1.token-1"), TaskId.of(RUN, TOKEN_1));
  }

  @Test
  void theIdempotencyKeyTakesOnlyVisibleAscii() {
    assertEquals("k-1", new IdempotencyKey("k-1").value());
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey(null));
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey(""));
    assertRefused(Code.INVALID_INPUT,
        () -> new IdempotencyKey("k".repeat(IdempotencyKey.MAX_LENGTH + 1)));
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey("k 1"));
    assertRefused(Code.INVALID_INPUT, () -> new IdempotencyKey("k\u007f"));
  }

  @Test
  void theActorIsThePersonOrTheSystemAndTheRequestGetsIt() {
    CommandRequest request = new CommandRequest(new IdempotencyKey("k-1"),
        "hash", "corr");

    assertEquals("p-ana", Actor.of(ANA).value());
    assertEquals("system", Actor.system().value());
    assertEquals(new CommandContext(Actor.of(ANA), new IdempotencyKey("k-1"),
        "hash", "corr"), request.by(Actor.of(ANA)));
    assertThrows(IllegalArgumentException.class,
        () -> new CommandRequest(new IdempotencyKey("k-1"), "hash", " "));
  }

  @Test
  void theRevisionsOnlyGoForward() {
    assertEquals(new Revision(1), Revision.unsaved().next());
    assertThrows(IllegalArgumentException.class, () -> new Revision(-1));
    assertThrows(IllegalArgumentException.class, () -> new RunPause(true, -1));
  }

  @Test
  void theDecisionCarriesWhatTheActionNeedsAndEachExitOnce() {
    assertRefused(Code.INVALID_INPUT,
        () -> new TaskDecision(Action.CHOOSE, List.of("x-1", "x-1"),
            Map.of(), Optional.empty(), Optional.empty()));
    assertRefused(Code.INVALID_INPUT, () -> new TaskDecision(Action.CHOOSE,
        List.of(), Map.of(), Optional.empty(), Optional.empty()));
    assertRefused(Code.INVALID_INPUT, () -> new TaskDecision(Action.RAISE,
        List.of(), Map.of(), Optional.empty(), Optional.of(" ")));
    assertRefused(Code.INVALID_INPUT, () -> new TaskDecision(Action.COMPLETE,
        List.of(), Map.of(), Optional.empty(), Optional.of("e-1")));
    assertEquals(Optional.empty(), new TaskDecision(Action.COMPLETE,
        List.of(), Map.of(), Optional.of(""), Optional.empty()).note());
  }

  @Test
  void theGrantsRefuseWhatThePersonCannotDo() {
    WorkspaceGrants none = new WorkspaceGrants(WORKSPACE, ANA, Set.of());

    new WorkspaceGrants(WORKSPACE, ANA, Set.of(TaskPermission.COMPLETE))
        .require(TaskPermission.COMPLETE);
    assertRefused(Code.FORBIDDEN, () -> none.require(TaskPermission.COMPLETE));
    assertEquals(Optional.of(TaskPermission.COMPLETE),
        TaskPermission.of("tasks:complete"));
    assertEquals(Optional.of(TaskPermission.READ),
        TaskPermission.of("tasks:read"));
    assertEquals(Optional.empty(), TaskPermission.of("boards:read"));
  }

  @Test
  void onlySupersededAndClosedAreFinal() {
    assertTrue(TaskState.SUPERSEDED.isFinal());
    assertTrue(TaskState.CLOSED.isFinal());
    assertFalse(TaskState.BLOCKED.isFinal());
    assertFalse(TaskState.DECIDED.isFinal());
  }

  @Test
  void theStateIsFoundByTheNameTheApiUses() {
    assertEquals(Optional.of(TaskState.BLOCKED), TaskState.of("blocked"));
    assertEquals(Optional.empty(), TaskState.of("waiting"));
  }

  @Test
  void eachEnumNamesItsValueAsTheContractsDo() {
    assertEquals("superseded", TaskState.SUPERSEDED.value());
    assertEquals("step_already_resolved",
        RejectionReason.STEP_ALREADY_RESOLVED.value());
    assertEquals("raise", Action.RAISE.value());
    assertEquals("subprocess", TaskForm.StepKind.SUBPROCESS.value());
    assertEquals("complete", TaskForm.Resolution.COMPLETE.value());
    assertEquals("checkbox", TaskForm.FieldType.CHECKBOX.value());
  }

  @Test
  void eachFactNamesTheTypeOfItsEnvelope() {
    List<TaskFact> facts = List.of(
        new TaskFact.TaskOpened(AT, "r", "a", "c", "b", "p", 1, "s", "S"),
        new TaskFact.TaskDecided(AT, "r", "a", "s", "complete", List.of(),
            Map.of(), Optional.empty(), Optional.empty()),
        new TaskFact.TaskBlocked(AT, 1), new TaskFact.TaskReleased(AT, 2),
        new TaskFact.TaskReopened(AT, "open", "run_paused", Optional.empty()),
        new TaskFact.TaskSuperseded(AT, "run_closed"),
        new TaskFact.TaskClosed(AT));

    assertEquals(List.of("task.opened.v1", "task.decided.v1",
        "task.blocked.v1", "task.released.v1", "task.reopened.v1",
        "task.superseded.v1", "task.closed.v1"),
        facts.stream().map(TaskFact::type).toList());
  }
}
