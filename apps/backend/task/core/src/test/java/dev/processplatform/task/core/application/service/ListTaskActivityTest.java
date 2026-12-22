package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.BUYERS;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskActivity;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.TaskActivities;
import io.smallrye.mutiny.Uni;

class ListTaskActivityTest {

  private static final TaskActivity CLAIMED = new TaskActivity("e-2",
      "task.claimed.v1", "p-ana", Instant.parse("2026-12-10T12:05:00Z"),
      "req-1", "key-1", "{\"taskId\":\"r-1.token-1\"}");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryTasks tasks = new InMemoryTasks();
  private final FakePeople people = new FakePeople();
  private final List<TaskActivities.Listing> listings = new ArrayList<>();
  private final TaskActivities activities = this::page;
  private final ListTaskActivity listTaskActivity = new ListTaskActivity(
      grants, people, tasks, activities);

  private Uni<TaskActivities.Results> page(WorkspaceId workspace,
      TaskActivities.Listing listing) {
    listings.add(listing);
    return Uni.createFrom()
        .item(new TaskActivities.Results(List.of(CLAIMED), "next"));
  }

  @BeforeEach
  void storeTheTaskAndAllowReading() {
    tasks.put(WORKSPACE, openTask(approvalForm()));
    grants.allow(WORKSPACE, TaskPermission.READ);
  }

  private Uni<TaskActivities.Results> list(WorkspaceId workspace,
      TaskId task, String cursor) {
    return listTaskActivity.execute(new ListTaskActivity.Command(
        new TaskTarget(workspace, task), cursor));
  }

  @Test
  void listsAPageOfTheHistoryWithTheCursorAndTheSizeOfThePage() {
    TaskActivities.Results page = await(list(WORKSPACE, TASK, "cursor-1"));

    assertEquals(List.of(CLAIMED), page.entries());
    assertEquals("next", page.nextCursor());
    assertEquals(List.of(new TaskActivities.Listing(TASK, "cursor-1", 20)),
        listings);
    assertEquals(20, ListTaskActivity.PAGE_SIZE);
  }

  @Test
  void answersNotFoundForATaskThatDoesNotExist() {
    assertFails(Code.NOT_FOUND,
        list(WORKSPACE, new TaskId("r-9.token-9"), null));
    assertTrue(listings.isEmpty());
  }

  @Test
  void answersNotFoundForTheTaskOfAnotherWorkspace() {
    WorkspaceId other = new WorkspaceId("w-2");
    grants.allow(other, TaskPermission.READ);

    assertFails(Code.NOT_FOUND, list(other, TASK, null));
    assertTrue(listings.isEmpty());
  }

  @Test
  void hidesTheHistoryOfATaskThePersonDoesNotSee() {
    tasks.put(WORKSPACE, openTask(TaskAssignee.role(BUYERS),
        Optional.empty()));
    people.join(WORKSPACE, ANA);

    assertFails(Code.NOT_FOUND, list(WORKSPACE, TASK, null));
    assertTrue(listings.isEmpty());
  }

  @Test
  void refusesWhoCannotReadTheTasks() {
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);

    assertFails(Code.FORBIDDEN, list(WORKSPACE, TASK, null));
    assertTrue(listings.isEmpty());
  }
}
