package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.MANAGER;
import static dev.processplatform.task.core.TaskSamples.NOW;
import static dev.processplatform.task.core.TaskSamples.SOUTH;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.by;
import static dev.processplatform.task.core.TaskSamples.caller;
import static dev.processplatform.task.core.TaskSamples.nextRevision;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static dev.processplatform.task.core.TaskSamples.openTaskFor;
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
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;

class ClaimTaskTest {

  private final FakeGrants grants = new FakeGrants();
  private final FakePeople people = new FakePeople();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final ClaimTask claimTask = new ClaimTask(grants, people, tasks,
      CLOCK);

  @BeforeEach
  void storeATaskOfTheBuyersAndAllowCompleting() {
    tasks.put(WORKSPACE,
        openTask(TaskAssignee.role(BUYERS), Optional.empty()));
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);
    people.join(WORKSPACE, ANA, BUYERS).join(WORKSPACE, BRUNO, BUYERS);
  }

  private static ClaimTask.Command claim(TaskId task, String key) {
    return new ClaimTask.Command(new TaskTarget(WORKSPACE, task),
        new CommandRequest(new IdempotencyKey(key), "hash-" + key, "corr-1"));
  }

  @Test
  void claimsTheTaskAsThePersonWhoAsked() {
    HumanTask task = await(claimTask.execute(claim(TASK, "k-claim")));

    assertEquals(Optional.of(new TaskClaim(ANA, NOW)), task.claim());
    TaskClaimed claimed = (TaskClaimed) tasks.facts().get(0);
    assertEquals("p-ana", claimed.occurrence().actor());
    assertEquals("k-claim", claimed.occurrence().cause());
  }

  @Test
  void ofTwoPeopleClaimingAtOnceTheSecondGetsAlreadyClaimed() {
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      HumanTask stored = tasks.get(WORKSPACE, TASK);
      tasks.put(WORKSPACE, nextRevision(stored.claim(caller(BRUNO, BUYERS),
          by(Actor.of(BRUNO), "k-bruno")).state()));
    });

    assertFails(Code.TASK_ALREADY_CLAIMED,
        claimTask.execute(claim(TASK, "k-ana")));
    assertEquals(1, tasks.writes());
    assertEquals(BRUNO,
        tasks.get(WORKSPACE, TASK).claim().orElseThrow().person());
  }

  @Test
  void claimingAgainTheTaskThePersonHoldsWritesNothing() {
    await(claimTask.execute(claim(TASK, "k-1")));

    await(claimTask.execute(claim(TASK, "k-2")));

    assertEquals(1, tasks.writes());
  }

  @Test
  void theRoleCountsAsTheAccessSaysAtEachRequest() {
    people.join(WORKSPACE, ANA);
    assertFails(Code.NOT_ELIGIBLE, claimTask.execute(claim(TASK, "k-1")));

    people.join(WORKSPACE, ANA, BUYERS);

    assertEquals(ANA, await(claimTask.execute(claim(TASK, "k-2"))).claim()
        .orElseThrow().person());
  }

  @Test
  void aCandidateByGroupClaimsTheTaskAndWhoIsNotACandidateDoesNot() {
    tasks.put(WORKSPACE, openTaskFor(TaskAssignee.person(BRUNO),
        TaskAssignee.group(LEGAL), TaskAssignee.group(MANAGER)));
    people.joinGroups(WORKSPACE, ANA, SOUTH);
    assertFails(Code.NOT_ELIGIBLE, claimTask.execute(claim(TASK, "k-1")));

    people.joinGroups(WORKSPACE, ANA, MANAGER);

    assertEquals(ANA, await(claimTask.execute(claim(TASK, "k-2"))).claim()
        .orElseThrow().person());
  }

  @Test
  void theTaskOfAPersonDoesNotAskTheAccessForRoles() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.person(ANA),
        Optional.empty()));

    await(claimTask.execute(claim(TASK, "k-1")));

    assertEquals(0, people.reads());
  }

  @Test
  void aTaskPastItsDueDateIsRefusedAsExpired() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.anyone(), Optional.of(NOW)));

    assertFails(Code.TASK_EXPIRED, claimTask.execute(claim(TASK, "k-1")));
  }

  @Test
  void withoutThePermissionOrTheTaskNothingIsClaimed() {
    assertFails(Code.NOT_FOUND,
        claimTask.execute(claim(new TaskId("r-1.token-9"), "k-1")));
    grants.allow(WORKSPACE, TaskPermission.READ);
    assertFails(Code.FORBIDDEN, claimTask.execute(claim(TASK, "k-1")));
    assertEquals(List.of(), tasks.facts());
  }
}
