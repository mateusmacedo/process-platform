package dev.playground.task.core.application.service;

import static dev.playground.task.core.TaskSamples.BUYERS;
import static dev.playground.task.core.TaskSamples.CLOCK;
import static dev.playground.task.core.TaskSamples.NOW;
import static dev.playground.task.core.TaskSamples.TASK;
import static dev.playground.task.core.TaskSamples.TOKEN_1;
import static dev.playground.task.core.TaskSamples.WORKSPACE;
import static dev.playground.task.core.TaskSamples.approvalForm;
import static dev.playground.task.core.TaskSamples.await;
import static dev.playground.task.core.TaskSamples.context;
import static dev.playground.task.core.TaskSamples.dispatch;
import static dev.playground.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.task.core.domain.model.Actor;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.Revision;
import dev.playground.task.core.domain.model.TaskAssignee;
import dev.playground.task.core.domain.model.TaskDispatch;
import dev.playground.task.core.domain.model.TaskFact;
import dev.playground.task.core.domain.model.TaskState;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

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

    assertEquals(TaskAssignee.role(BUYERS), task.assignee());
    assertEquals(Optional.of(NOW.plusSeconds(600)), task.dueAt());
  }

  @Test
  void theSameMessageDeliveredTwiceOpensOneTask() {
    await(openTask.execute(dispatched));

    HumanTask again = await(openTask.execute(dispatched));

    assertEquals(new Revision(1), again.revision());
    assertEquals(1, tasks.writes());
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
