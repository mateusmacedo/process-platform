package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.BOARD;
import static dev.processplatform.task.core.TaskSamples.CARD;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.PROCESS;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.TOKEN_2;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.context;
import static dev.processplatform.task.core.TaskSamples.dispatch;
import static dev.processplatform.task.core.TaskSamples.nextRevision;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RejectionReason;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import io.smallrye.mutiny.Uni;

class RunTasksMessagesTest {

  private static final TaskId SECOND = TaskId.of(RUN, TOKEN_2);
  private static final RunId OTHER_RUN = new RunId("r-2");
  private static final TaskId OTHER = TaskId.of(OTHER_RUN, TOKEN_1);

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final BlockRunTasks blockRunTasks = new BlockRunTasks(tasks, CLOCK);
  private final ReleaseRunTasks releaseRunTasks = new ReleaseRunTasks(tasks,
      CLOCK);
  private final CloseRunTasks closeRunTasks = new CloseRunTasks(tasks, CLOCK);
  private final ApplyDecisionRejection applyDecisionRejection = new ApplyDecisionRejection(
      tasks, CLOCK);

  @BeforeEach
  void storeTheTasksOfTwoRuns() {
    tasks.put(WORKSPACE, open(dispatch(TOKEN_1, approvalForm())));
    tasks.put(WORKSPACE, open(dispatch(TOKEN_2, approvalForm())));
    tasks.put(WORKSPACE,
        open(new TaskDispatch(WORKSPACE, OTHER, OTHER_RUN, TOKEN_1, CARD,
            BOARD, PROCESS, "n-1", "Etapa", approvalForm())));
  }

  private static HumanTask open(TaskDispatch dispatch) {
    return HumanTask.open(dispatch, bySystem("evt-dispatch")).state();
  }

  private static CommandContext event(String key) {
    return context(Actor.system(), key);
  }

  private TaskState stateOf(TaskId task) {
    return tasks.get(WORKSPACE, task).state();
  }

  private void decideTheFirst() {
    HumanTask first = tasks.get(WORKSPACE, TASK);
    tasks.put(WORKSPACE,
        first.decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS).state());
  }

  @Test
  void thePauseBlocksAndTheResumptionReleasesEveryTaskOfTheRun() {
    List<HumanTask> blocked = await(blockRunTasks.execute(
        new BlockRunTasks.Command(WORKSPACE, RUN, 4, event("evt-paused"))));
    assertEquals(TaskState.BLOCKED, stateOf(SECOND));

    await(releaseRunTasks.execute(new ReleaseRunTasks.Command(WORKSPACE, RUN,
        5, event("evt-resumed"))));

    assertEquals(2, blocked.size());
    assertEquals(TaskState.OPEN, stateOf(TASK));
    assertEquals(TaskState.OPEN, stateOf(SECOND));
    assertEquals(TaskState.OPEN, stateOf(OTHER));
    assertEquals(4, tasks.writes());
  }

  @Test
  void aResumptionDeliveredBeforeThePauseKeepsTheTasksOpen() {
    await(releaseRunTasks.execute(new ReleaseRunTasks.Command(WORKSPACE, RUN,
        5, event("evt-resumed"))));

    await(blockRunTasks.execute(
        new BlockRunTasks.Command(WORKSPACE, RUN, 4, event("evt-paused"))));

    assertEquals(TaskState.OPEN, stateOf(TASK));
    assertEquals(2, tasks.writes());
  }

  @Test
  void theEndClosesTheTasksOfTheRunThatAreNotFinal() {
    decideTheFirst();
    await(applyDecisionRejection.execute(new ApplyDecisionRejection.Command(
        WORKSPACE, TASK, RejectionReason.STEP_ALREADY_RESOLVED,
        event("evt-rejected"))));

    await(closeRunTasks.execute(
        new CloseRunTasks.Command(WORKSPACE, RUN, 9, event("evt-closed"))));

    assertEquals(TaskState.SUPERSEDED, stateOf(TASK));
    assertEquals(TaskState.CLOSED, stateOf(SECOND));
    assertEquals(TaskState.OPEN, stateOf(OTHER));
  }

  @Test
  void aDecisionRejectedByThePauseGoesBackToTheTask() {
    decideTheFirst();

    HumanTask task = await(applyDecisionRejection
        .execute(new ApplyDecisionRejection.Command(WORKSPACE, TASK,
            RejectionReason.RUN_PAUSED, event("evt-rejected"))));

    assertEquals(TaskState.OPEN, task.state());
  }

  @Test
  void aRejectionOfATaskThatIsNotDecidedWritesNothing() {
    await(applyDecisionRejection.execute(new ApplyDecisionRejection.Command(
        WORKSPACE, TASK, RejectionReason.RUN_CLOSED, event("evt-rejected"))));

    assertEquals(0, tasks.writes());
    assertFails(Code.NOT_FOUND,
        applyDecisionRejection.execute(new ApplyDecisionRejection.Command(
            WORKSPACE, new TaskId("r-9.token-1"), RejectionReason.RUN_CLOSED,
            event("evt-rejected"))));
  }

  @Test
  void blocksAgainWhenTheTaskChangedSinceTheRead() {
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      tasks.put(WORKSPACE, nextRevision(tasks.get(WORKSPACE, TASK)));
    });

    await(blockRunTasks.execute(
        new BlockRunTasks.Command(WORKSPACE, RUN, 4, event("evt-paused"))));

    assertEquals(TaskState.BLOCKED, stateOf(TASK));
    assertEquals(3, tasks.writes());
  }

  @Test
  void givesUpWithConflictWhenTheTaskKeepsChanging() {
    tasks.interfere(() -> {
      tasks.put(WORKSPACE, nextRevision(tasks.get(WORKSPACE, TASK)));
    });

    assertFails(Code.CONFLICT, closeRunTasks.execute(
        new CloseRunTasks.Command(WORKSPACE, RUN, 9, event("evt-closed"))));
    assertEquals(TaskWrites.ATTEMPTS, tasks.writes());
  }

  @Test
  void aFailureOfTheStorageIsNotTriedAgain() {
    tasks.interfere(() -> {
      throw new IllegalStateException("tabela fora do ar");
    });
    Uni<List<HumanTask>> closing = closeRunTasks
        .execute(new CloseRunTasks.Command(WORKSPACE, RUN, 9, event("e")));

    assertThrows(IllegalStateException.class, () -> await(closing));
    assertEquals(1, tasks.writes());
  }
}
