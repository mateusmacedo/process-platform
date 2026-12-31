package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.claimedBy;
import static dev.processplatform.task.core.TaskSamples.nextRevision;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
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
    return assign(TaskCandidates.of(assignee), key);
  }

  private static AssignTask.Command assign(TaskCandidates candidates,
      String key) {
    return assign(candidates, key, Revision.unsaved());
  }

  private static AssignTask.Command assign(TaskCandidates candidates,
      String key, Revision read) {
    return new AssignTask.Command(new TaskTarget(WORKSPACE, TASK), candidates,
        read,
        new CommandRequest(new IdempotencyKey(key), "hash-" + key, "corr-1"));
  }

  @Test
  void assignsTheTaskToAMemberAndFreesIt() {
    HumanTask task = await(assignTask
        .execute(assign(TaskAssignee.person(BRUNO), "k-assign")));

    assertEquals(TaskCandidates.of(TaskAssignee.person(BRUNO)),
        task.candidates());
    assertEquals(Optional.empty(), task.claim());
    TaskAssigned assigned = (TaskAssigned) tasks.facts().get(0);
    assertEquals(List.of("PERSON#p-bruno"), assigned.candidates());
    assertEquals("p-ana", assigned.occurrence().actor());
  }

  @Test
  void assignsTheTaskToSeveralCandidatesAtOnce() {
    people.join(WORKSPACE, ANA);
    TaskCandidates candidates = new TaskCandidates(
        List.of(TaskAssignee.person(BRUNO), TaskAssignee.person(ANA),
            TaskAssignee.role(BUYERS), TaskAssignee.group(LEGAL)));

    HumanTask task = await(
        assignTask.execute(assign(candidates, "k-assign")));

    assertEquals(candidates, task.candidates());
    TaskAssigned assigned = (TaskAssigned) tasks.facts().get(0);
    assertEquals(List.of("GROUP#g-legal", "PERSON#p-ana", "PERSON#p-bruno",
        "ROLE#role-buyers"), assigned.candidates());
    assertEquals(2, people.reads());
  }

  @Test
  void namesEachPersonWhoIsNotAMemberAndAssignsNobody() {
    PersonId carla = new PersonId("p-carla");
    TaskCandidates candidates = new TaskCandidates(
        List.of(TaskAssignee.person(carla), TaskAssignee.person(BRUNO),
            TaskAssignee.person(ANA)));

    TaskError error = assertFails(Code.ASSIGNEE_NOT_MEMBER,
        assignTask.execute(assign(candidates, "k-assign")));

    assertEquals(List.of("p-ana", "p-carla"),
        error.fields().stream().map(TaskError.Field::name).toList());
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAPersonWhoIsNotAMemberOfTheWorkspace() {
    people.leave(WORKSPACE, BRUNO);

    assertFails(Code.ASSIGNEE_NOT_MEMBER, assignTask
        .execute(assign(TaskAssignee.person(BRUNO), "k-assign")));
    assertEquals(0, tasks.writes());
  }

  @Test
  void assignsToARoleAGroupOrAnyMemberWithoutAskingTheAccess() {
    for (TaskCandidates candidates : List.of(
        TaskCandidates.of(TaskAssignee.role(BUYERS)), TaskCandidates.anyone(),
        TaskCandidates.of(TaskAssignee.group(LEGAL)))) {
      Revision read = tasks.get(WORKSPACE, TASK).revision();

      HumanTask assigned = await(assignTask
          .execute(assign(candidates, "k-" + read.value(), read)));

      assertEquals(candidates, assigned.candidates());
    }
    assertEquals(0, people.reads());
  }

  @Test
  void refusesToIndicateNobody() {
    assertFails(Code.INVALID_INPUT,
        assignTask.execute(assign(TaskCandidates.nobody(), "k-assign")));
    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesAStaleRevision() {
    tasks.put(WORKSPACE, nextRevision(tasks.get(WORKSPACE, TASK)));

    assertFails(Code.PRECONDITION_FAILED, assignTask
        .execute(assign(TaskAssignee.person(BRUNO), "k-assign")));
    assertEquals(0, tasks.writes());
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
