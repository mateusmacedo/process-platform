package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.SOUTH;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static dev.processplatform.task.core.TaskSamples.openTaskFor;
import static dev.processplatform.task.core.TaskSamples.orderData;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;

class ViewTaskTest {

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final ViewTask viewTask = new ViewTask(grants, people, tasks);

  @BeforeEach
  void storeTheTaskAndAllowReading() {
    tasks.put(WORKSPACE, openTask(approvalForm()));
    grants.allow(WORKSPACE, TaskPermission.READ);
  }

  @Test
  void readsTheTaskOfTheWorkspace() {
    assertEquals(tasks.get(WORKSPACE, TASK),
        await(viewTask.execute(new TaskTarget(WORKSPACE, TASK))).task());
  }

  @Test
  void bringsTheProcessDataTheTaskOpenedWith() {
    tasks.putProcessData(WORKSPACE, TASK, orderData());

    assertEquals(orderData(),
        await(viewTask.execute(new TaskTarget(WORKSPACE, TASK))).data());
  }

  @Test
  void bringsNoProcessDataForATaskOpenedWithoutIt() {
    assertEquals(ProcessData.NONE,
        await(viewTask.execute(new TaskTarget(WORKSPACE, TASK))).data());
  }

  @Test
  void answersNotFoundForATaskThatDoesNotExist() {
    assertFails(Code.NOT_FOUND, viewTask
        .execute(new TaskTarget(WORKSPACE, new TaskId("r-9.token-9"))));
  }

  @Test
  void refusesWhoCannotReadTheTasks() {
    WorkspaceId other = new WorkspaceId("w-2");
    grants.allow(other);

    assertFails(Code.FORBIDDEN,
        viewTask.execute(new TaskTarget(other, TASK)));
  }

  @Test
  void hidesTheTaskOfARoleThePersonDoesNotHave() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.role(BUYERS),
        Optional.empty()));
    people.join(WORKSPACE, ANA);

    assertFails(Code.NOT_FOUND,
        viewTask.execute(new TaskTarget(WORKSPACE, TASK)));
  }

  @Test
  void showsTheTaskOfARoleThePersonHasNow() {
    HumanTask ofBuyers = openTask(TaskAssignee.role(BUYERS),
        Optional.empty());
    tasks.put(WORKSPACE, ofBuyers);
    people.join(WORKSPACE, ANA, BUYERS);

    assertEquals(ofBuyers,
        await(viewTask.execute(new TaskTarget(WORKSPACE, TASK))).task());
  }

  @Test
  void showsTheTaskOfSeveralCandidatesToWhoIsInTheGroupNow() {
    HumanTask shared = openTaskFor(TaskAssignee.person(BRUNO),
        TaskAssignee.group(LEGAL));
    tasks.put(WORKSPACE, shared);
    people.joinGroups(WORKSPACE, ANA, SOUTH);

    assertFails(Code.NOT_FOUND,
        viewTask.execute(new TaskTarget(WORKSPACE, TASK)));

    people.joinGroups(WORKSPACE, ANA, LEGAL);

    assertEquals(shared,
        await(viewTask.execute(new TaskTarget(WORKSPACE, TASK))).task());
  }

  @Test
  void whoAssignsTheTasksSeesItWithoutAskingTheAccessForRoles() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.role(BUYERS),
        Optional.empty()));
    grants.allow(WORKSPACE, TaskPermission.READ, TaskPermission.ASSIGN);

    await(viewTask.execute(new TaskTarget(WORKSPACE, TASK)));

    assertEquals(0, people.reads());
  }
}
