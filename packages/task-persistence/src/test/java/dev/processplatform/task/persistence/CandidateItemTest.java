package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.TaskSamples.STORED;
import static dev.processplatform.task.persistence.TaskSamples.TASK;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

class CandidateItemTest {

  private static final TaskAssignee LEGAL = TaskAssignee
      .group(new GroupRef(GroupKind.GROUP, new GroupId("g-legal")));
  private static final TaskAssignee SOUTH = TaskAssignee
      .group(new GroupRef(GroupKind.UNIT, new GroupId("u-south")));
  private static final TaskAssignee BUYERS = TaskAssignee
      .role(new RoleId("role-buyers"));
  private static final String LISTED = "open#2026-12-10T09:30:00.500000000Z"
      + "#r-1.token-1";
  private static final Authorship BY_ANA = new Authorship(WORKSPACE,
      TaskSamples.ANA, new IdempotencyKey("k-1"), TaskSamples.OPENED);

  private static HumanTask taskOf(TaskAssignee... candidates) {
    return TaskSamples.claimedTask(TASK,
        new TaskCandidates(List.of(candidates)), 0);
  }

  @Test
  void givesAPlaceToEachCandidateAfterTheFirst() {
    List<Map<String, AttributeValue>> places = CandidateItem.of(WORKSPACE,
        taskOf(LEGAL, BUYERS, SOUTH));

    assertEquals(List.of(
        Map.of("pk", AttributeValue.fromS("WS#w-1#TASK#r-1.token-1"), "sk",
            AttributeValue.fromS("CANDIDATE#ROLE#role-buyers"), "gsi4pk",
            AttributeValue.fromS("WS#w-1#ASSIGNEE#ROLE#role-buyers"),
            "gsi4sk", AttributeValue.fromS(LISTED), "taskId",
            AttributeValue.fromS("r-1.token-1")),
        Map.of("pk", AttributeValue.fromS("WS#w-1#TASK#r-1.token-1"), "sk",
            AttributeValue.fromS("CANDIDATE#UNIT#u-south"), "gsi4pk",
            AttributeValue.fromS("WS#w-1#ASSIGNEE#UNIT#u-south"), "gsi4sk",
            AttributeValue.fromS(LISTED), "taskId",
            AttributeValue.fromS("r-1.token-1"))),
        places);
  }

  @Test
  void givesNoPlaceToTheTaskOfASingleCandidate() {
    assertEquals(List.of(), CandidateItem.of(WORKSPACE, taskOf(LEGAL)));
  }

  @Test
  void givesNoPlaceToTheTaskOfNobody() {
    assertEquals(List.of(), CandidateItem.of(WORKSPACE, taskOf()));
  }

  @Test
  void tellsThePlaceFromTheTask() {
    HumanTask task = taskOf(LEGAL, BUYERS);

    assertTrue(CandidateItem
        .isPlace(CandidateItem.of(WORKSPACE, task).get(0)));
    assertFalse(
        CandidateItem.isPlace(TaskItem.of(WORKSPACE, task, STORED)));
  }

  @Test
  void holdsTheTaskWhileItsStateAndItsCandidateAreTheSame() {
    HumanTask task = taskOf(LEGAL, BUYERS);
    Map<String, AttributeValue> place = CandidateItem.of(WORKSPACE, task)
        .get(0);

    assertTrue(CandidateItem.holds(place, task));
    assertFalse(CandidateItem.holds(place, task.close(BY_ANA).state()));
    assertFalse(CandidateItem.holds(place,
        task.reassign(TaskCandidates.of(LEGAL), BY_ANA).state()));
  }

  @Test
  void removesOnlyThePlacesTheTaskLeft() {
    List<Map<String, AttributeValue>> stored = CandidateItem.of(WORKSPACE,
        taskOf(LEGAL, BUYERS, SOUTH));

    List<TransactWriteItem> removals = CandidateItem.removals("task-test",
        stored, WORKSPACE, taskOf(LEGAL, SOUTH));

    assertEquals(1, removals.size());
    assertEquals("task-test", removals.get(0).delete().tableName());
    assertEquals(
        Map.of("pk", AttributeValue.fromS("WS#w-1#TASK#r-1.token-1"), "sk",
            AttributeValue.fromS("CANDIDATE#ROLE#role-buyers")),
        removals.get(0).delete().key());
  }
}
