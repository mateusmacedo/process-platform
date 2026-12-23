package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.TOKEN_1;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.claimedBy;
import static dev.processplatform.task.core.TaskSamples.nextRevision;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskClaim;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WithdrawalReason;

class DecideTaskTest {

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final DecideTask decideTask = new DecideTask(grants, people, tasks,
      new DecisionFiles(new FakeTaskFiles(), new FakeTaskFileContents()),
      CLOCK, EXPRESSIONS,
      new FieldChecks(new FakeFieldChecker(), FieldChecks.DEADLINE));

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
          stored.decide(choose("x-no"), bySystem("k-other"), EXPRESSIONS)
              .state()));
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

  @Test
  void whoHasTheRoleDecidesTheTaskOfTheRoleAndClaimsIt() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.role(BUYERS),
        Optional.empty()));
    people.join(WORKSPACE, ANA, BUYERS);

    HumanTask task = await(
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));

    assertEquals(TaskState.DECIDED, task.state());
    assertEquals(Optional.of(new TaskClaim(ANA, NOW)), task.claim());
  }

  @Test
  void whoDoesNotAnswerForTheTaskGetsNotAssignee() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.role(BUYERS),
        Optional.empty()));
    people.join(WORKSPACE, ANA);

    assertFails(Code.NOT_ASSIGNEE,
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));
  }

  @Test
  void aTaskClaimedByAnotherPersonGetsNotAssignee() {
    tasks.put(WORKSPACE, claimedBy(openTask(approvalForm()), BRUNO));

    assertFails(Code.NOT_ASSIGNEE,
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));
  }

  @Test
  void aLateDecisionGetsTaskExpired() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.anyone(),
        Optional.of(NOW.minusSeconds(1))));

    assertFails(Code.TASK_EXPIRED,
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));
  }

  @Test
  void aDecisionOnASupersededTaskGetsTaskSuperseded() {
    tasks.put(WORKSPACE, openTask(approvalForm()).withdraw(RUN, TOKEN_1,
        WithdrawalReason.PATH_ENDED, bySystem("e")).state());

    assertFails(Code.TASK_SUPERSEDED,
        decideTask.execute(decision(TASK, choose("x-ok"), "k-decide")));
  }
}
