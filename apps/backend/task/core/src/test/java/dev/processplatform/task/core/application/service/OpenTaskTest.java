package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.context;
import static dev.processplatform.task.core.TaskSamples.dispatch;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static dev.processplatform.task.core.TaskSamples.orderData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunPause;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskPriority;
import dev.processplatform.task.core.domain.model.TaskState;

class OpenTaskTest {

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final OpenTask openTask = new OpenTask(tasks, CLOCK);
  private final OpenTask.Command dispatched = new OpenTask.Command(
      dispatch(TOKEN_1, approvalForm()),
      context(Actor.system(), "evt-dispatch"));

  @Test
  void opensTheTaskOfTheActivation() {
    HumanTask task = await(openTask.execute(dispatched));

    assertEquals(TASK, task.id());
    assertEquals(TaskState.OPEN, task.state());
    assertEquals(new Revision(1), task.revision());
    assertEquals(List.of("task.opened.v1"),
        tasks.facts().stream().map(TaskFact::type).toList());
  }

  @Test
  void opensTheTaskWithTheAssigneeAndTheDueDateOfTheDispatch() {
    TaskDispatch base = dispatch(TOKEN_1, approvalForm());
    TaskDispatch ofBuyers = new TaskDispatch(base.workspace(), base.task(),
        base.run(), base.activation(), base.card(), base.board(),
        base.process(), base.step(), base.stepName(), base.form(),
        TaskAssignee.role(BUYERS), Optional.of(NOW.plusSeconds(600)));

    HumanTask task = await(openTask.execute(new OpenTask.Command(ofBuyers,
        context(Actor.system(), "evt-dispatch"))));

    assertEquals(TaskCandidates.of(TaskAssignee.role(BUYERS)),
        task.candidates());
    assertEquals(Optional.of(NOW.plusSeconds(600)), task.dueAt());
  }

  @Test
  void opensTheTaskOfNobodyInsteadOfOpeningItToAnyMember() {
    OpenTask.Command ofNobody = new OpenTask.Command(
        dispatch(TaskCandidates.nobody()),
        context(Actor.system(), "evt-dispatch"));

    HumanTask task = await(openTask.execute(ofNobody));

    assertEquals(TaskState.OPEN, task.state());
    assertEquals(TaskCandidates.nobody(),
        tasks.get(WORKSPACE, TASK).candidates());
  }

  @Test
  void keepsTheProcessDataOfTheDispatchWithTheTask() {
    await(openTask.execute(new OpenTask.Command(
        dispatch(TaskPriority.DEFAULT, orderData()),
        context(Actor.system(), "evt-dispatch"))));

    assertEquals(orderData(), await(tasks.processData(WORKSPACE, TASK)));
  }

  @Test
  void theSameMessageDeliveredTwiceOpensOneTask() {
    await(openTask.execute(dispatched));

    HumanTask again = await(openTask.execute(dispatched));

    assertEquals(new Revision(1), again.revision());
    assertEquals(1, tasks.writes());
  }

  @Test
  void opensTheTaskAlreadyClosedWhenTheRunEndedBeforeTheDispatch() {
    tasks.putRunStatus(WORKSPACE,
        new RunStatus(RUN, RunPause.unknown(), true, 12, new Revision(1)));

    HumanTask task = await(openTask.execute(dispatched));

    assertEquals(TaskState.CLOSED, task.state());
    assertEquals(List.of("task.opened.v1", "task.closed.v1"),
        tasks.facts().stream().map(TaskFact::type).toList());
  }

  @Test
  void opensTheTaskBlockedWhenTheRunPausedBeforeTheDispatch() {
    tasks.putRunStatus(WORKSPACE,
        new RunStatus(RUN, new RunPause(true, 9), false, 0, new Revision(1)));

    HumanTask task = await(openTask.execute(dispatched));

    assertEquals(TaskState.BLOCKED, task.state());
    assertEquals(new RunPause(true, 9), task.runPause());
  }

  @Test
  void opensTheTaskOpenWhenTheRunWasResumedBeforeTheDispatch() {
    tasks.putRunStatus(WORKSPACE, new RunStatus(RUN, new RunPause(false, 10),
        false, 0, new Revision(2)));

    HumanTask task = await(openTask.execute(dispatched));

    assertEquals(TaskState.OPEN, task.state());
    assertEquals(new RunPause(false, 10), task.runPause());
  }

  @Test
  void readsTheRunAgainWhenItPausedBetweenTheReadAndTheCreation() {
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      tasks.putRunStatus(WORKSPACE, new RunStatus(RUN, new RunPause(true, 9),
          false, 0, new Revision(1)));
    });

    HumanTask task = await(openTask.execute(dispatched));

    assertEquals(TaskState.BLOCKED, task.state());
    assertEquals(2, tasks.writes());
    assertEquals(List.of("task.opened.v1", "task.blocked.v1"),
        tasks.facts().stream().map(TaskFact::type).toList());
  }

  @Test
  void twoDeliveriesAtOnceOpenOneTask() {
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      tasks.put(WORKSPACE, openTask(approvalForm()));
    });

    HumanTask task = await(openTask.execute(dispatched));

    assertEquals(Revision.unsaved(), task.revision());
    assertTrue(tasks.facts().isEmpty());
  }
}
