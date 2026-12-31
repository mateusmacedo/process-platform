package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.nextRevision;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskFact.TaskPrioritized;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskPriority;

class ChangeTaskPriorityTest {

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final ChangeTaskPriority changeTaskPriority = new ChangeTaskPriority(
      grants, tasks, CLOCK);

  @BeforeEach
  void storeAnOpenTaskAndAllowAssigning() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.anyone(), Optional.empty()));
    grants.allow(WORKSPACE, TaskPermission.ASSIGN);
  }

  private static ChangeTaskPriority.Command prioritize(TaskId task,
      int priority, String key) {
    return new ChangeTaskPriority.Command(new TaskTarget(WORKSPACE, task),
        new TaskPriority(priority), Revision.unsaved(),
        new CommandRequest(new IdempotencyKey(key), "hash-" + key, "corr-1"));
  }

  @Test
  void savesTheNewPriorityWithItsFact() {
    HumanTask task = await(
        changeTaskPriority.execute(prioritize(TASK, 2, "k-priority")));

    assertEquals(new TaskPriority(2), task.priority());
    assertEquals(new TaskPriority(2),
        tasks.get(WORKSPACE, TASK).priority());
    TaskPrioritized fact = (TaskPrioritized) tasks.facts().get(0);
    assertEquals(2, fact.priority());
    assertEquals("p-ana", fact.occurrence().actor());
  }

  @Test
  void writesNothingWhenTheTaskAlreadyHasThePriority() {
    await(changeTaskPriority.execute(prioritize(TASK, 5, "k-priority")));

    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesTheRevisionTheTaskNoLongerHasAfterALostWrite() {
    HumanTask stored = tasks.get(WORKSPACE, TASK);
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      tasks.put(WORKSPACE, nextRevision(stored));
    });

    assertFails(Code.PRECONDITION_FAILED,
        changeTaskPriority.execute(prioritize(TASK, 0, "k-priority")));
    assertEquals(new TaskPriority(5),
        tasks.get(WORKSPACE, TASK).priority());
  }

  @Test
  void refusesAStaleRevisionEvenWithoutAChange() {
    tasks.put(WORKSPACE, nextRevision(tasks.get(WORKSPACE, TASK)));

    assertFails(Code.PRECONDITION_FAILED,
        changeTaskPriority.execute(prioritize(TASK, 5, "k-priority")));
  }

  @Test
  void refusesAFinalTaskWithTheErrorOfItsState() {
    tasks.put(WORKSPACE, tasks.get(WORKSPACE, TASK).close(bySystem("e"))
        .state());

    assertFails(Code.TASK_CLOSED,
        changeTaskPriority.execute(prioritize(TASK, 2, "k-priority")));
  }

  @Test
  void answersNotFoundForATaskThatDoesNotExist() {
    assertFails(Code.NOT_FOUND, changeTaskPriority
        .execute(prioritize(new TaskId("r-9.token-9"), 2, "k-priority")));
  }

  @Test
  void refusesWhoDoesNotAssignTheTasks() {
    grants.allow(WORKSPACE, TaskPermission.READ, TaskPermission.COMPLETE);

    assertFails(Code.FORBIDDEN,
        changeTaskPriority.execute(prioritize(TASK, 2, "k-priority")));
    assertEquals(List.of(), tasks.facts());
  }
}
