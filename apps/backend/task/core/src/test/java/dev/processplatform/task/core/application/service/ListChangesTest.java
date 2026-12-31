package dev.processplatform.task.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.openTask;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.ChangeScope;
import dev.processplatform.task.core.domain.model.ResourceChange;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Changes;
import io.smallrye.mutiny.Uni;

class ListChangesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Duration PATIENCE = Duration.ofSeconds(5);
  private static final ResourceChange CHANGED = new ResourceChange(
      "task", "x-1", 4,
      new ChangeScope(Optional.of("b-1"), Optional.of("c-1"),
          Optional.empty(), Optional.empty()),
      "task.claimed.v1", Instant.parse("2026-12-15T11:59:30Z"));
  private static final Changes.Page PAGE = new Changes.Page(List.of(CHANGED),
      "cursor-2", true);

  private record Reading(WorkspaceId workspace, Optional<String> after) {
  }

  private final FakeGrants grants = new FakeGrants().allow(WORKSPACE,
      TaskPermission.READ, TaskPermission.ASSIGN);
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final List<Integer> hidden = new ArrayList<>();
  private TaskCandidates former = TaskCandidates.nobody();
  private final List<Reading> readings = new ArrayList<>();
  private final Changes changes = (workspace, after) -> {
    readings.add(new Reading(workspace, after));
    return Uni.createFrom().item(PAGE);
  };
  private final ListChanges listChanges = new ListChanges(grants, changes,
      tasks, people, this::formerOf, (workspace, count) -> hidden.add(count));

  private Uni<TaskCandidates> formerOf(WorkspaceId workspace, TaskId task,
      Instant reassignedAt) {
    return Uni.createFrom().item(former);
  }

  private Changes.Page list(ListChanges.Command command) {
    return listChanges.execute(command).await().atMost(PATIENCE);
  }

  private TaskError.Code refusal(ListChanges.Command command) {
    return assertThrows(TaskError.class, () -> list(command)).code();
  }

  @Test
  void answersThePageTheLogGivesAfterTheCursor() {
    Changes.Page page = list(
        new ListChanges.Command(WORKSPACE, Optional.of("cursor-1")));

    assertEquals(PAGE, page);
    assertEquals(List.of(new Reading(WORKSPACE, Optional.of("cursor-1"))),
        readings);
  }

  @Test
  void asksTheLogForTheCurrentPositionWithoutACursor() {
    list(new ListChanges.Command(WORKSPACE, Optional.empty()));

    assertEquals(List.of(new Reading(WORKSPACE, Optional.empty())),
        readings);
  }

  @Test
  void leavesOutTheTaskTheReaderCannotSee() {
    grants.allow(WORKSPACE, TaskPermission.READ);
    tasks.put(WORKSPACE, assignedToBruno());

    Changes.Page page = list(
        new ListChanges.Command(WORKSPACE, Optional.of("cursor-1")));

    assertEquals(new Changes.Page(List.of(), "cursor-2", true), page);
    assertEquals(List.of(1), hidden);
  }

  @Test
  void leavesOutTheTaskThatNoLongerExists() {
    grants.allow(WORKSPACE, TaskPermission.READ);

    Changes.Page page = list(
        new ListChanges.Command(WORKSPACE, Optional.of("cursor-1")));

    assertEquals(List.of(), page.changes());
    assertEquals("cursor-2", page.cursor());
  }

  @Test
  void keepsTheTaskTheReaderAnswersFor() {
    grants.allow(WORKSPACE, TaskPermission.READ);
    tasks.put(WORKSPACE, openTask(TaskAssignee.anyone(), Optional.empty()));
    Changes.Page own = new Changes.Page(List.of(changeOf(TASK.value())),
        "cursor-2", false);
    ListChanges reading = new ListChanges(grants,
        (workspace, after) -> Uni.createFrom().item(own), tasks, people,
        this::formerOf, (workspace, count) -> hidden.add(count));

    Changes.Page page = reading
        .execute(new ListChanges.Command(WORKSPACE, Optional.empty())).await()
        .atMost(PATIENCE);

    assertEquals(own, page);
    assertEquals(List.of(), hidden);
  }

  @Test
  void tellsWhoLostTheTaskAboutTheReassignmentAndNothingAfterIt() {
    grants.allow(WORKSPACE, TaskPermission.READ);
    tasks.put(WORKSPACE, assignedToBruno());
    former = TaskCandidates.anyone();
    ResourceChange reassigned = changeOf(TASK.value(), "task.assigned.v1");
    ResourceChange claimed = changeOf(TASK.value(), "task.claimed.v1");

    Changes.Page page = pageOf(List.of(reassigned, claimed));

    assertEquals(List.of(reassigned), page.changes());
    assertEquals(List.of(1), hidden);
  }

  @Test
  void readsTheRolesOfThePersonOnlyWhenTheFormerCandidatesNeedThem() {
    grants.allow(WORKSPACE, TaskPermission.READ);
    tasks.put(WORKSPACE, assignedToBruno());
    former = TaskCandidates.of(TaskAssignee.role(new RoleId("role-buyers")));
    ResourceChange reassigned = changeOf(TASK.value(), "task.assigned.v1");

    assertEquals(List.of(), pageOf(List.of(reassigned)).changes());
    assertEquals(1, people.reads());
  }

  @Test
  void hidesTheReassignmentFromWhoNeverAnsweredForTheTask() {
    grants.allow(WORKSPACE, TaskPermission.READ);
    tasks.put(WORKSPACE, assignedToBruno());
    former = TaskCandidates.of(TaskAssignee.person(BRUNO));

    Changes.Page page = pageOf(
        List.of(changeOf(TASK.value(), "task.assigned.v1")));

    assertEquals(List.of(), page.changes());
    assertEquals(List.of(1), hidden);
  }

  private Changes.Page pageOf(List<ResourceChange> logged) {
    Changes log = (workspace, after) -> Uni.createFrom()
        .item(new Changes.Page(logged, "cursor-2", false));
    return new ListChanges(grants, log, tasks, people, this::formerOf,
        (workspace, count) -> hidden.add(count))
        .execute(new ListChanges.Command(WORKSPACE, Optional.empty()))
        .await().atMost(PATIENCE);
  }

  @Test
  void answersWhoAssignsTheTasksWithoutReadingAny() {
    tasks.put(WORKSPACE, assignedToBruno());

    list(new ListChanges.Command(WORKSPACE, Optional.empty()));

    assertEquals(0, people.reads());
    assertEquals(List.of(), hidden);
  }

  private static HumanTask assignedToBruno() {
    return openTask(TaskAssignee.person(BRUNO), Optional.empty());
  }

  private static ResourceChange changeOf(String task) {
    return changeOf(task, CHANGED.type());
  }

  private static ResourceChange changeOf(String task, String type) {
    return new ResourceChange("task", task, 1, CHANGED.scope(), type,
        CHANGED.occurredAt());
  }

  @Test
  void refusesWithoutTheReadPermission() {
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);

    assertEquals(TaskError.Code.FORBIDDEN,
        refusal(new ListChanges.Command(WORKSPACE, Optional.empty())));
    assertEquals(TaskError.Code.FORBIDDEN, refusal(
        new ListChanges.Command(WORKSPACE, Optional.of("cursor-1"))));
    assertTrue(readings.isEmpty());
  }

  @Test
  void refusesTheWorkspaceWhereThePersonHasNoPermission() {
    ListChanges.Command elsewhere = new ListChanges.Command(
        new WorkspaceId("w-2"), Optional.of("cursor-1"));

    assertEquals(TaskError.Code.FORBIDDEN, refusal(elsewhere));
    assertTrue(readings.isEmpty());
  }
}
