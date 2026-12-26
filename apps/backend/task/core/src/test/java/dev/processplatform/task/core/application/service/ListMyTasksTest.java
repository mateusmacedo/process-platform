package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BRUNO;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.LAWYERS;
import static dev.processplatform.task.core.TaskSamples.LEGAL;
import static dev.processplatform.task.core.TaskSamples.MANAGER;
import static dev.processplatform.task.core.TaskSamples.SOUTH;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.bySystem;
import static dev.processplatform.task.core.TaskSamples.dispatch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskState;

class ListMyTasksTest {

  private final FakeGrants grants = new FakeGrants();
  private final FakePeople people = new FakePeople();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final ListMyTasks listMyTasks = new ListMyTasks(grants, people,
      tasks);

  @BeforeEach
  void storeTasksOfEachAssigneeAndAllowReading() {
    grants.allow(WORKSPACE, TaskPermission.READ);
    people.join(WORKSPACE, ANA);
    store("t-ana", 1, TaskAssignee.person(ANA), TaskState.OPEN);
    store("t-bruno", 2, TaskAssignee.person(BRUNO), TaskState.OPEN);
    store("t-buyers", 3, TaskAssignee.role(BUYERS), TaskState.OPEN);
    store("t-lawyers", 4, TaskAssignee.role(LAWYERS), TaskState.OPEN);
    store("t-anyone", 5, TaskAssignee.anyone(), TaskState.OPEN);
  }

  private void store(String token, int minutesAfter, TaskAssignee assignee,
      TaskState state) {
    store(token, minutesAfter, TaskCandidates.of(assignee), state);
  }

  private void store(String token, int minutesAfter,
      TaskCandidates candidates, TaskState state) {
    TaskDispatch base = dispatch(new ActivationId(token), approvalForm());
    HumanTask opened = HumanTask.open(base, bySystem("evt-" + token))
        .state();
    tasks.put(WORKSPACE,
        new HumanTask(opened.id(), opened.workspace(), opened.run(),
            opened.activation(), opened.card(), opened.board(),
            opened.process(), opened.step(), opened.stepName(),
            opened.form(), state, opened.runPause(), opened.decided(),
            CLOCK.instant().plus(Duration.ofMinutes(minutesAfter)),
            opened.revision(), Optional.empty(), candidates,
            Optional.empty(), Optional.empty()));
  }

  private ListMyTasks.Command open(String cursor) {
    return new ListMyTasks.Command(WORKSPACE, Optional.of(TaskState.OPEN),
        cursor);
  }

  private static List<String> ids(ListTasks.Page page) {
    List<String> ids = new ArrayList<>();
    for (HumanTask task : page.tasks()) {
      ids.add(task.id().value());
    }
    return ids;
  }

  @Test
  void listsTheTasksOfThePersonOfHerRolesAndOfAnyMember() {
    people.join(WORKSPACE, ANA, BUYERS);

    ListTasks.Page page = await(listMyTasks.execute(open(null)));

    assertEquals(List.of("r-1.t-ana", "r-1.t-buyers", "r-1.t-anyone"),
        ids(page));
    assertNull(page.nextCursor());
  }

  @Test
  void listsTheTasksOfHerGroupsPositionsAndUnits() {
    store("t-legal", 6, TaskAssignee.group(LEGAL), TaskState.OPEN);
    store("t-manager", 7, TaskAssignee.group(MANAGER), TaskState.OPEN);
    store("t-south", 8, TaskAssignee.group(SOUTH), TaskState.OPEN);
    people.joinGroups(WORKSPACE, ANA, LEGAL, SOUTH);

    assertEquals(List.of("r-1.t-ana", "r-1.t-anyone", "r-1.t-legal",
        "r-1.t-south"), ids(await(listMyTasks.execute(open(null)))));
  }

  @Test
  void listsOnceTheTaskSheReachesByMoreThanOneCandidate() {
    store("t-shared", 6, new TaskCandidates(
        List.of(TaskAssignee.person(ANA), TaskAssignee.person(BRUNO),
            TaskAssignee.group(LEGAL), TaskAssignee.group(SOUTH))),
        TaskState.OPEN);
    people.joinGroups(WORKSPACE, ANA, LEGAL, SOUTH);

    assertEquals(List.of("r-1.t-ana", "r-1.t-anyone", "r-1.t-shared"),
        ids(await(listMyTasks.execute(open(null)))));
  }

  @Test
  void theTaskOfNobodyIsInNoInboxNotEvenOfWhoAssignsTheTasks() {
    store("t-nobody", 6, TaskCandidates.nobody(), TaskState.OPEN);
    grants.allow(WORKSPACE, TaskPermission.READ, TaskPermission.ASSIGN);

    assertEquals(List.of("r-1.t-ana", "r-1.t-anyone"),
        ids(await(listMyTasks.execute(open(null)))));
  }

  @Test
  void aRoleGainedOrLostCountsAtTheNextRead() {
    List<String> before = ids(await(listMyTasks.execute(open(null))));
    people.join(WORKSPACE, ANA, BUYERS);
    List<String> gained = ids(await(listMyTasks.execute(open(null))));
    people.join(WORKSPACE, ANA, LAWYERS);
    List<String> swapped = ids(await(listMyTasks.execute(open(null))));

    assertEquals(List.of("r-1.t-ana", "r-1.t-anyone"), before);
    assertEquals(List.of("r-1.t-ana", "r-1.t-buyers", "r-1.t-anyone"),
        gained);
    assertEquals(List.of("r-1.t-ana", "r-1.t-lawyers", "r-1.t-anyone"),
        swapped);
  }

  @Test
  void whoIsNotAMemberSeesOnlyTheirOwnTasksAndTheTasksOfAnyMember() {
    people.leave(WORKSPACE, ANA);

    assertEquals(List.of("r-1.t-ana", "r-1.t-anyone"),
        ids(await(listMyTasks.execute(open(null)))));
  }

  @Test
  void listsOnlyTheStateThatIsAsked() {
    store("t-closed", 6, TaskAssignee.anyone(), TaskState.CLOSED);

    ListTasks.Page all = await(listMyTasks.execute(
        new ListMyTasks.Command(WORKSPACE, Optional.empty(), null)));

    assertEquals(List.of("r-1.t-closed", "r-1.t-ana", "r-1.t-anyone"),
        ids(all));
  }

  @Test
  void aRoleGainedBetweenTwoPagesStartsFromTheBeginningOfItsTasks() {
    for (int index = 1; index <= ListTasks.PAGE_SIZE; index++) {
      store("t-more-" + index, 10 + index, TaskAssignee.anyone(),
          TaskState.OPEN);
    }

    ListTasks.Page first = await(listMyTasks.execute(open(null)));
    people.join(WORKSPACE, ANA, BUYERS);
    ListTasks.Page second = await(
        listMyTasks.execute(open(first.nextCursor())));

    assertEquals(ListTasks.PAGE_SIZE, first.tasks().size());
    assertEquals(List.of("r-1.t-buyers", "r-1.t-more-19", "r-1.t-more-20"),
        ids(second));
    assertNull(second.nextCursor());
  }

  @Test
  void refusesWhoCannotReadTheTasks() {
    grants.allow(WORKSPACE);

    assertFails(Code.FORBIDDEN, listMyTasks.execute(open(null)));
  }
}
