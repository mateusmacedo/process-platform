package dev.playground.task.core.application.service;

import static dev.playground.task.core.TaskSamples.BRUNO;
import static dev.playground.task.core.TaskSamples.CLOCK;
import static dev.playground.task.core.TaskSamples.TASK;
import static dev.playground.task.core.TaskSamples.WORKSPACE;
import static dev.playground.task.core.TaskSamples.approvalForm;
import static dev.playground.task.core.TaskSamples.assertFails;
import static dev.playground.task.core.TaskSamples.await;
import static dev.playground.task.core.TaskSamples.bySystem;
import static dev.playground.task.core.TaskSamples.choose;
import static dev.playground.task.core.TaskSamples.nextRevision;
import static dev.playground.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.task.core.TaskError.Code;
import dev.playground.task.core.domain.model.Actor;
import dev.playground.task.core.domain.model.CommandRequest;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.IdempotencyKey;
import dev.playground.task.core.domain.model.TaskDecision;
import dev.playground.task.core.domain.model.TaskFact.TaskDecided;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.TaskPermission;
import dev.playground.task.core.domain.model.TaskState;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DecideTaskTest {

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final DecideTask decideTask = new DecideTask(grants, tasks, CLOCK);

  @BeforeEach
  void storeTheTaskAndAllowTheDecision() {
    tasks.put(WORKSPACE, openTask(approvalForm()));
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);
  }

  private static DecideTask.Command decision(TaskId task,
      TaskDecision decision, String key) {
    return new DecideTask.Command(new TaskTarget(WORKSPACE, task), decision,
        new CommandRequest(new IdempotencyKey(key), "hash-" + key, "corr-1"));
  }

  @Test
  void decidesAsThePersonWhoAsked() {
    HumanTask task = await(
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));

    assertEquals(TaskState.DECIDED, task.state());
    assertEquals(Actor.of(FakeGrants.ANA),
        task.decided().orElseThrow().by());
    TaskDecided decided = (TaskDecided) tasks.facts().get(0);
    assertEquals("p-ana", decided.occurrence().actor());
    assertEquals("k-decide", decided.occurrence().cause());
  }

  @Test
  void ofTwoPeopleDecidingAtOnceTheSecondGetsTaskClosed() {
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      HumanTask stored = tasks.get(WORKSPACE, TASK);
      tasks.put(WORKSPACE, nextRevision(
          stored.decide(choose("x-no"), bySystem("k-other")).state()));
    });
    grants.actAs(BRUNO);

    assertFails(Code.TASK_CLOSED,
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));
    assertEquals(1, tasks.writes());
  }

  @Test
  void aBlockedTaskRefusesWithRunPaused() {
    tasks.put(WORKSPACE, openTask(approvalForm()).block(3, bySystem("e"))
        .state());

    assertFails(Code.RUN_PAUSED,
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));
  }

  @Test
  void withoutThePermissionOrTheTaskNothingIsDecided() {
    assertFails(Code.NOT_FOUND, decideTask.execute(
        decision(new TaskId("r-1.token-9"), choose("x-ok"), "k-decide")));
    grants.allow(WORKSPACE);
    assertFails(Code.FORBIDDEN,
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));
    assertEquals(List.of(), tasks.facts());
  }
}
