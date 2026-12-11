package dev.playground.task.core.application.service;

import static dev.playground.task.core.TaskSamples.TASK;
import static dev.playground.task.core.TaskSamples.WORKSPACE;
import static dev.playground.task.core.TaskSamples.approvalForm;
import static dev.playground.task.core.TaskSamples.assertFails;
import static dev.playground.task.core.TaskSamples.await;
import static dev.playground.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.task.core.TaskError.Code;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.TaskPermission;
import dev.playground.task.core.domain.model.WorkspaceId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ViewTaskTest {

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final ViewTask viewTask = new ViewTask(grants, tasks);

  @BeforeEach
  void storeTheTaskAndAllowReading() {
    tasks.put(WORKSPACE, openTask(approvalForm()));
    grants.allow(WORKSPACE, TaskPermission.READ);
  }

  @Test
  void readsTheTaskOfTheWorkspace() {
    assertEquals(tasks.get(WORKSPACE, TASK),
        await(viewTask.execute(new TaskTarget(WORKSPACE, TASK))));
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
}
