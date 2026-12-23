package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.byAna;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.context;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RejectionReason;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WithdrawalReason;

class StepEndMessagesTest {

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final WithdrawTask withdrawTask = new WithdrawTask(tasks, CLOCK);
  private final ApplyDecisionRejection applyDecisionRejection = new ApplyDecisionRejection(
      tasks, CLOCK);

  @BeforeEach
  void storeTheOpenTask() {
    tasks.put(WORKSPACE, openTask(approvalForm()));
  }

  private static CommandContext event(String key) {
    return context(Actor.system(), key);
  }

  private WithdrawTask.Command withdrawal(TaskId task) {
    return new WithdrawTask.Command(WORKSPACE, task, RUN, TOKEN_1,
        WithdrawalReason.INTERRUPTED, event("evt-withdrawn"));
  }

  @Test
  void supersedesTheTaskWhoseStepClosedWithoutTheDecision() {
    HumanTask task = await(withdrawTask.execute(withdrawal(TASK)));

    assertEquals(TaskState.SUPERSEDED, task.state());
    assertEquals(1, tasks.writes());
  }

  @Test
  void writesNothingWhenTheSameWithdrawalArrivesAgain() {
    await(withdrawTask.execute(withdrawal(TASK)));

    await(withdrawTask.execute(withdrawal(TASK)));

    assertEquals(1, tasks.writes());
  }

  @Test
  void theDueDateLeavesTheTaskExpiredAndALateRejectionChangesNothing() {
    HumanTask open = tasks.get(WORKSPACE, TASK);
    tasks.put(WORKSPACE,
        open.decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS).state());

    HumanTask expired = await(withdrawTask.execute(new WithdrawTask.Command(
        WORKSPACE, TASK, RUN, TOKEN_1, WithdrawalReason.EXPIRED,
        event("evt-expired"))));
    HumanTask after = await(applyDecisionRejection
        .execute(new ApplyDecisionRejection.Command(WORKSPACE, TASK,
            RejectionReason.STEP_ALREADY_RESOLVED, event("evt-rejected"))));

    assertEquals(TaskState.EXPIRED, expired.state());
    assertEquals(TaskState.EXPIRED, after.state());
    assertEquals(1, tasks.writes());
  }

  @Test
  void failsTheWithdrawalOfATaskThatHasNotArrivedYet() {
    assertFails(Code.NOT_FOUND,
        withdrawTask.execute(withdrawal(new TaskId("r-9.token-1"))));
  }

  @Test
  void returnsTheTaskToThePersonWithTheTextOfTheRefusal() {
    HumanTask open = tasks.get(WORKSPACE, TASK);
    tasks.put(WORKSPACE,
        open.decide(choose("x-ok"), byAna("k-decide"), EXPRESSIONS).state());

    HumanTask task = await(applyDecisionRejection
        .execute(new ApplyDecisionRejection.Command(WORKSPACE, TASK,
            RejectionReason.INVALID_DECISION,
            Optional.of("Preencha o campo Nota."), event("evt-rejected"))));

    assertEquals(TaskState.OPEN, task.state());
    assertEquals(Optional.of("Preencha o campo Nota."), task.rejection());
  }
}
