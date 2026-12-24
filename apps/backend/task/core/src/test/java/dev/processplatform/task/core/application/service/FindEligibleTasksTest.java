package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.openTaskFor;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;

class FindEligibleTasksTest {

  private final FakeGrants grants = new FakeGrants();
  private final FakePeople people = new FakePeople();
  private final FindEligibleTasks findEligibleTasks = new FindEligibleTasks(
      grants, people);

  @BeforeEach
  void anaDistributesTheTasks() {
    grants.allow(WORKSPACE, TaskPermission.READ, TaskPermission.ASSIGN);
    people.join(WORKSPACE, ANA);
  }

  private Set<TaskId> eligibleAmong(HumanTask... tasks) {
    return await(findEligibleTasks.execute(
        new FindEligibleTasks.Command(WORKSPACE, List.of(tasks))));
  }

  @Test
  void distributingTheTasksIsNotAnsweringForThem() {
    HumanTask task = openTaskFor(TaskAssignee.person(BRUNO),
        TaskAssignee.group(LEGAL));

    assertEquals(Set.of(), eligibleAmong(task));

    people.joinGroups(WORKSPACE, ANA, LEGAL);

    assertEquals(Set.of(TASK), eligibleAmong(task));
  }

  @Test
  void whoHasTheRoleOfACandidateAnswersForTheTask() {
    HumanTask task = openTaskFor(TaskAssignee.role(BUYERS),
        TaskAssignee.group(LEGAL));
    people.join(WORKSPACE, ANA, BUYERS);

    assertEquals(Set.of(TASK), eligibleAmong(task));
  }

  @Test
  void asksTheAccessOnlyWhenACandidateDependsOnIt() {
    assertEquals(Set.of(TASK),
        eligibleAmong(openTaskFor(TaskAssignee.person(ANA))));
    assertEquals(Set.of(), eligibleAmong());
    assertEquals(0, people.reads());
  }

  @Test
  void whoLeftTheWorkspaceAnswersForNoRoleNorGroup() {
    people.leave(WORKSPACE, ANA);

    assertEquals(Set.of(), eligibleAmong(openTaskFor(
        TaskAssignee.role(BUYERS), TaskAssignee.group(LEGAL))));
  }
}
