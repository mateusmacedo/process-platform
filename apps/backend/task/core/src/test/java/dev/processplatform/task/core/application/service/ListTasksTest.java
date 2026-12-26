package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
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
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;

class ListTasksTest {

  private static final BoardId OTHER_BOARD = new BoardId("b-2");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final ListTasks listTasks = new ListTasks(grants, people, tasks);

  @BeforeEach
  void allowReading() {
    grants.allow(WORKSPACE, TaskPermission.READ);
  }

  private void store(String token, int minutesAfter, BoardId board,
      TaskState state) {
    store(token, minutesAfter, board, state, TaskAssignee.anyone());
  }

  private void store(String token, int minutesAfter, BoardId board,
      TaskState state, TaskAssignee assignee) {
    store(token, minutesAfter, board, state, TaskCandidates.of(assignee));
  }

  private void store(String token, int minutesAfter, BoardId board,
      TaskState state, TaskCandidates candidates) {
    TaskDispatch base = dispatch(new ActivationId(token), approvalForm());
    TaskDispatch onBoard = new TaskDispatch(base.workspace(), base.task(),
        base.run(), base.activation(), base.card(), board, base.process(),
        base.step(), base.stepName(), base.form());
    HumanTask opened = HumanTask.open(onBoard, bySystem("evt-" + token))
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

  private static List<String> ids(ListTasks.Page page) {
    List<String> ids = new ArrayList<>();
    for (HumanTask task : page.tasks()) {
      ids.add(task.id().value());
    }
    return ids;
  }

  private static ListTasks.Command open(Optional<BoardId> board,
      String cursor) {
    return new ListTasks.Command(WORKSPACE, Optional.of(TaskState.OPEN), board,
        cursor);
  }

  @Test
  void listsTheOpenTasksFromTheOldestToTheNewest() {
    store("token-2", 5, OTHER_BOARD, TaskState.OPEN);
    store("token-1", 1, OTHER_BOARD, TaskState.OPEN);
    store("token-3", 3, OTHER_BOARD, TaskState.BLOCKED);

    ListTasks.Page page = await(listTasks.execute(open(Optional.empty(),
        null)));

    assertEquals(List.of("r-1.token-1", "r-1.token-2"), ids(page));
    assertNull(page.nextCursor());
  }

  @Test
  void listsOnlyTheTasksOfTheBoardWhenItIsAsked() {
    store("token-1", 1, OTHER_BOARD, TaskState.OPEN);
    store("token-2", 2, new BoardId("b-1"), TaskState.OPEN);

    ListTasks.Page page = await(
        listTasks.execute(open(Optional.of(OTHER_BOARD), null)));

    assertEquals(List.of("r-1.token-1"), ids(page));
  }

  @Test
  void listsEveryStateWhenNoneIsAsked() {
    store("token-1", 1, OTHER_BOARD, TaskState.OPEN);
    store("token-2", 2, OTHER_BOARD, TaskState.CLOSED);

    ListTasks.Page page = await(listTasks.execute(new ListTasks.Command(
        WORKSPACE, Optional.empty(), Optional.empty(), null)));

    assertEquals(List.of("r-1.token-2", "r-1.token-1"), ids(page));
  }

  @Test
  void pagesWithTheCursorOfThePreviousPage() {
    for (int index = 1; index <= ListTasks.PAGE_SIZE + 1; index++) {
      store("token-" + index, index, OTHER_BOARD, TaskState.OPEN);
    }

    ListTasks.Page first = await(
        listTasks.execute(open(Optional.empty(), null)));
    ListTasks.Page second = await(
        listTasks.execute(open(Optional.empty(), first.nextCursor())));

    assertEquals(ListTasks.PAGE_SIZE, first.tasks().size());
    assertEquals(List.of("r-1.token-21"), ids(second));
    assertNull(second.nextCursor());
  }

  @Test
  void refusesWhoCannotReadTheTasksOfTheWorkspace() {
    WorkspaceId other = new WorkspaceId("w-2");

    assertFails(Code.FORBIDDEN, listTasks.execute(new ListTasks.Command(other,
        Optional.empty(), Optional.empty(), null)));
  }

  @Test
  void listsOnlyTheTasksThePersonAnswersFor() {
    store("token-1", 1, OTHER_BOARD, TaskState.OPEN,
        TaskAssignee.role(BUYERS));
    store("token-2", 2, OTHER_BOARD, TaskState.OPEN,
        TaskAssignee.person(ANA));
    store("token-3", 3, OTHER_BOARD, TaskState.OPEN);
    people.join(WORKSPACE, ANA);

    ListTasks.Page page = await(
        listTasks.execute(open(Optional.empty(), null)));

    assertEquals(List.of("r-1.token-2", "r-1.token-3"), ids(page));
  }

  @Test
  void aRoleGainedShowsItsTasksAtTheNextRead() {
    store("token-1", 1, OTHER_BOARD, TaskState.OPEN,
        TaskAssignee.role(BUYERS));
    people.join(WORKSPACE, ANA);
    List<String> before = ids(
        await(listTasks.execute(open(Optional.empty(), null))));

    people.join(WORKSPACE, ANA, BUYERS);

    assertEquals(List.of(), before);
    assertEquals(List.of("r-1.token-1"),
        ids(await(listTasks.execute(open(Optional.empty(), null)))));
  }

  @Test
  void whoAssignsTheTasksListsThemAllWithoutAskingTheAccess() {
    store("token-1", 1, OTHER_BOARD, TaskState.OPEN,
        TaskAssignee.role(BUYERS));
    grants.allow(WORKSPACE, TaskPermission.READ, TaskPermission.ASSIGN);

    ListTasks.Page page = await(
        listTasks.execute(open(Optional.empty(), null)));

    assertEquals(List.of("r-1.token-1"), ids(page));
    assertEquals(0, people.reads());
  }

  @Test
  void onlyWhoAssignsTheTasksListsTheOneOfNobody() {
    store("token-1", 1, OTHER_BOARD, TaskState.OPEN, TaskCandidates.nobody());
    people.join(WORKSPACE, ANA, BUYERS);
    List<String> before = ids(
        await(listTasks.execute(open(Optional.of(OTHER_BOARD), null))));

    grants.allow(WORKSPACE, TaskPermission.READ, TaskPermission.ASSIGN);

    assertEquals(List.of(), before);
    assertEquals(List.of("r-1.token-1"), ids(
        await(listTasks.execute(open(Optional.of(OTHER_BOARD), null)))));
  }
}
