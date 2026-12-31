package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskDecision.Action;
import dev.processplatform.task.core.domain.port.out.Tasks;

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
    IdempotencyKey key = new IdempotencyKey("k-1");
    CommandRequest request = new CommandRequest(key, "hash", "corr");

    assertEquals("p-ana", Actor.of(ANA).value());
    assertEquals("system", Actor.system().value());
    assertEquals(new CommandContext(Actor.of(ANA), key, "hash", "corr"),
        request.by(Actor.of(ANA)));
    assertThrows(IllegalArgumentException.class,
        () -> new CommandRequest(key, "hash", " "));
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
    assertEquals(Optional.of(TaskPermission.ASSIGN),
        TaskPermission.of("tasks:assign"));
    assertEquals(Optional.empty(), TaskPermission.of("boards:read"));
  }

  @Test
  void eachAssigneeHasAStableKeyThatReadsBackTheSame() {
    TaskAssignee person = TaskAssignee.person(ANA);
    TaskAssignee role = TaskAssignee.role(new RoleId("role-1"));

    assertEquals("PERSON#p-ana", person.key());
    assertEquals("ROLE#role-1", role.key());
    assertEquals("ANYONE", TaskAssignee.anyone().key());
    assertEquals(person, TaskAssignee.ofKey("PERSON#p-ana"));
    assertEquals(role, TaskAssignee.ofKey("ROLE#role-1"));
    assertEquals(TaskAssignee.anyone(), TaskAssignee.ofKey("ANYONE"));
    assertThrows(IllegalArgumentException.class,
        () -> TaskAssignee.ofKey("TEAM#t-1"));
    assertThrows(IllegalArgumentException.class,
        () -> TaskAssignee.ofKey("ROLE#"));
  }

  @ParameterizedTest
  @CsvSource({"GROUP,group,GROUP#x-1", "POSITION,position,POSITION#x-1",
      "UNIT,unit,UNIT#x-1"})
  void eachKindOfGroupHasAStableTextAndKey(GroupKind kind, String value,
      String key) {
    TaskAssignee group = TaskAssignee
        .group(new GroupRef(kind, new GroupId("x-1")));

    assertEquals(value, kind.value());
    assertEquals(Optional.of(kind), GroupKind.of(value));
    assertEquals(key, group.key());
    assertEquals(group, TaskAssignee.ofKey(key));
  }

  @Test
  void aKindOfGroupTheTaskDoesNotKnowIsNotFound() {
    assertEquals(Optional.empty(), GroupKind.of("organization"));
  }

  @Test
  void theCallerAssignsWhenTheGrantsHaveTheAssignPermission() {
    WorkspaceGrants assigner = new WorkspaceGrants(WORKSPACE, ANA,
        Set.of(TaskPermission.ASSIGN));
    WorkspaceGrants reader = new WorkspaceGrants(WORKSPACE, ANA,
        Set.of(TaskPermission.READ));
    Set<RoleId> roles = Set.of(new RoleId("role-1"));
    Set<GroupRef> groups = Set.of(LEGAL);

    assertEquals(new Caller(ANA, roles, groups, true), Caller.of(assigner,
        new WorkspaceMember(WORKSPACE, ANA, roles, groups)));
    assertEquals(new Caller(ANA, Set.of(), Set.of(), false),
        Caller.of(reader));
  }

  @Test
  void theValuesOfTheAssignmentRefuseWhatIsMissing() {
    Instant at = Instant.parse("2026-12-10T12:00:00Z");
    Set<RoleId> noRoles = Set.of();
    Set<GroupRef> noGroups = Set.of();
    GroupId legal = LEGAL.id();

    assertThrows(IllegalArgumentException.class, () -> new RoleId(" "));
    assertThrows(IllegalArgumentException.class, () -> new GroupId(" "));
    assertThrows(NullPointerException.class, () -> new GroupRef(null, legal));
    assertThrows(NullPointerException.class,
        () -> TaskAssignee.group(null));
    assertThrows(NullPointerException.class, () -> new TaskClaim(null, at));
    assertThrows(NullPointerException.class,
        () -> new WorkspaceMember(WORKSPACE, null, noRoles, noGroups));
    assertThrows(NullPointerException.class,
        () -> new Caller(null, noRoles, noGroups, false));
    assertEquals(Set.of(),
        new WorkspaceMember(WORKSPACE, ANA, noRoles, noGroups).roles());
  }

  @Test
  void theListingByAssigneeNeedsAtLeastOneAssignee() {
    Set<TaskAssignee> none = Set.of();
    Optional<TaskState> anyState = Optional.empty();

    assertThrows(IllegalArgumentException.class,
        () -> new Tasks.AssigneeListing(none, anyState, null, 20));
  }

  @Test
  void onlySupersededClosedAndExpiredAreFinal() {
    assertTrue(TaskState.SUPERSEDED.isFinal());
    assertTrue(TaskState.CLOSED.isFinal());
    assertTrue(TaskState.EXPIRED.isFinal());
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
    assertEquals("expired", TaskState.EXPIRED.value());
    assertEquals("expired", WithdrawalReason.EXPIRED.value());
    assertEquals("cancelled", WithdrawalReason.CANCELLED.value());
    assertEquals("completion_condition",
        WithdrawalReason.COMPLETION_CONDITION.value());
    assertEquals("terminated", WithdrawalReason.TERMINATED.value());
    assertEquals("step_already_resolved",
        RejectionReason.STEP_ALREADY_RESOLVED.value());
    assertEquals("raise", Action.RAISE.value());
    assertEquals("subprocess", TaskForm.StepKind.SUBPROCESS.value());
    assertEquals("complete", TaskForm.Resolution.COMPLETE.value());
    assertEquals("checkbox", TaskForm.FieldType.CHECKBOX.value());
    assertEquals("list", TaskForm.FieldType.LIST.value());
    assertEquals("number", TaskForm.ItemType.NUMBER.value());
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
        new TaskFact.TaskClosed(AT), new TaskFact.TaskClaimed(AT),
        new TaskFact.TaskUnclaimed(AT),
        new TaskFact.TaskAssigned(AT, List.of("ANYONE"), List.of()),
        new TaskFact.TaskExpired(AT),
        new TaskFact.TaskInherited(AT, "r-0.a", List.of("ANYONE"), 5),
        new TaskFact.TaskPrioritized(AT, 1));

    assertEquals(List.of("task.opened.v1", "task.decided.v1",
        "task.blocked.v1", "task.released.v1", "task.reopened.v1",
        "task.superseded.v1", "task.closed.v1", "task.claimed.v1",
        "task.unclaimed.v1", "task.assigned.v1", "task.expired.v1",
        "task.inherited.v1", "task.prioritized.v1"),
        facts.stream().map(TaskFact::type).toList());
  }
}
