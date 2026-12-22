package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.claimedBy;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskPermission;

class AssignTaskTest {

  private final FakeGrants grants = new FakeGrants();
  private final FakePeople people = new FakePeople();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final AssignTask assignTask = new AssignTask(grants, people, tasks,
      CLOCK);

  @BeforeEach
  void storeATaskClaimedByAnaAndAllowAssigning() {
    tasks.put(WORKSPACE, claimedBy(
        openTask(TaskAssignee.anyone(), Optional.empty()), ANA));
    grants.allow(WORKSPACE, TaskPermission.ASSIGN);
    people.join(WORKSPACE, BRUNO);
  }

  private static AssignTask.Command assign(TaskAssignee assignee,
      String key) {
    return new AssignTask.Command(new TaskTarget(WORKSPACE, TASK), assignee,
        new CommandRequest(new IdempotencyKey(key), "hash-" + key, "corr-1"));
  }

  @Test
  void assignsTheTaskToAMemberAndFreesIt() {
    HumanTask task = await(assignTask
        .execute(assign(TaskAssignee.person(BRUNO), "k-assign")));

    assertEquals(TaskAssignee.person(BRUNO), task.assignee());
    assertEquals(Optional.empty(), task.claim());
    TaskAssigned assigned = (TaskAssigned) tasks.facts().get(0);
    assertEquals("PERSON#p-bruno", assigned.assignee());
    assertEquals("p-ana", assigned.occurrence().actor());
  }

  @Test
  void refusesAPersonWhoIsNotAMemberOfTheWorkspace() {
    people.leave(WORKSPACE, BRUNO);

    assertFails(Code.ASSIGNEE_NOT_MEMBER, assignTask
        .execute(assign(TaskAssignee.person(BRUNO), "k-assign")));
    assertEquals(0, tasks.writes());
  }

  @Test
  void assignsToARoleOrToAnyMemberWithoutAskingTheAccess() {
    assertEquals(TaskAssignee.role(BUYERS), await(assignTask
        .execute(assign(TaskAssignee.role(BUYERS), "k-1"))).assignee());
    assertEquals(TaskAssignee.anyone(), await(
        assignTask.execute(assign(TaskAssignee.anyone(), "k-2"))).assignee());
    assertEquals(0, people.reads());
  }

  @Test
  void refusesAFinalTaskWithTheErrorOfItsState() {
    tasks.put(WORKSPACE, tasks.get(WORKSPACE, TASK).close(bySystem("e"))
        .state());

    assertFails(Code.TASK_CLOSED, assignTask
        .execute(assign(TaskAssignee.person(BRUNO), "k-assign")));
  }

  @Test
  void refusesWhoDoesNotAssignTheTasks() {
    grants.allow(WORKSPACE, TaskPermission.READ, TaskPermission.COMPLETE);

    assertFails(Code.FORBIDDEN, assignTask
        .execute(assign(TaskAssignee.person(BRUNO), "k-assign")));
    assertEquals(List.of(), tasks.facts());
  }
}
