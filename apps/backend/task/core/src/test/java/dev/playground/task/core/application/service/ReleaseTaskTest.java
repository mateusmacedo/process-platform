package dev.playground.task.core.application.service;

import static dev.playground.task.core.TaskSamples.ANA;
import static dev.playground.task.core.TaskSamples.BRUNO;
import static dev.playground.task.core.TaskSamples.CLOCK;
import static dev.playground.task.core.TaskSamples.TASK;
import static dev.playground.task.core.TaskSamples.WORKSPACE;
import static dev.playground.task.core.TaskSamples.assertFails;
import static dev.playground.task.core.TaskSamples.await;
import static dev.playground.task.core.TaskSamples.claimedBy;
import static dev.playground.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.playground.task.core.TaskError.Code;
import dev.playground.task.core.domain.model.CommandRequest;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.IdempotencyKey;
import dev.playground.task.core.domain.model.TaskAssignee;
import dev.playground.task.core.domain.model.TaskFact.TaskUnclaimed;
import dev.playground.task.core.domain.model.TaskPermission;

class ReleaseTaskTest {

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final ReleaseTask releaseTask = new ReleaseTask(grants, tasks,
      CLOCK);
  private final HumanTask open = openTask(TaskAssignee.anyone(),
      Optional.empty());

  @BeforeEach
  void allowCompleting() {
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);
  }

  private static ReleaseTask.Command release(String key) {
    return new ReleaseTask.Command(new TaskTarget(WORKSPACE, TASK),
        new CommandRequest(new IdempotencyKey(key), "hash-" + key, "corr-1"));
  }

  @Test
  void givesBackTheTaskThePersonClaimed() {
    tasks.put(WORKSPACE, claimedBy(open, ANA));

    HumanTask task = await(releaseTask.execute(release("k-release")));

    assertEquals(Optional.empty(), task.claim());
    assertInstanceOf(TaskUnclaimed.class, tasks.facts().get(0));
  }

  @Test
  void refusesTheTaskSomeoneElseClaimed() {
    tasks.put(WORKSPACE, claimedBy(open, BRUNO));

    assertFails(Code.NOT_ASSIGNEE, releaseTask.execute(release("k-1")));
  }

  @Test
  void writesNothingForATaskNobodyClaimed() {
    tasks.put(WORKSPACE, open);

    await(releaseTask.execute(release("k-1")));

    assertEquals(0, tasks.writes());
  }

  @Test
  void refusesWhoCannotCompleteTheTasks() {
    tasks.put(WORKSPACE, claimedBy(open, ANA));
    grants.allow(WORKSPACE, TaskPermission.READ);

    assertFails(Code.FORBIDDEN, releaseTask.execute(release("k-1")));
  }
}
