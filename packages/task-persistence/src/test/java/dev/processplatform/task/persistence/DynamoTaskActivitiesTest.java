package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.TASK;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.TaskActivity;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import dev.processplatform.task.core.domain.port.out.TaskActivities;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoTaskActivitiesTest {

  private static final String SORT = "ACTIVITY#2026-12-10T12:00:00.000000000Z"
      + "#e-2";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTaskActivities activities = new DynamoTaskActivities(
      dynamo.client, MockedDynamo.CONFIG);

  private static final TaskClaimed CLAIMED = new TaskClaimed(
      TaskSamples.occurrence("p-ana", "k-2"));

  private static Map<String, AttributeValue> claimed() {
    return TaskActivityItem.of(WORKSPACE, TASK, CLAIMED, "e-2",
        TaskSamples.context(Actor.system(), "k-2"));
  }

  private static Map<String, AttributeValue> opened() {
    return TaskActivityItem.of(WORKSPACE, TASK,
        new TaskOpened(TaskSamples.occurrence("system", "evt-1"), "r-1",
            "token-1", "c-1", "b-1", "p-buy", 2, "approve", "Aprovar"),
        "e-1", TaskSamples.context(Actor.system(), "evt-1"));
  }

  private static String cursor(String sortKey) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(sortKey.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void listsTheHistoryFromTheMostRecentWithTheCursorOfTheNext() {
    dynamo.queryPages(QueryResponse.builder()
        .items(List.of(claimed(), opened()))
        .lastEvaluatedKey(Map.of("pk",
            AttributeValue.fromS("WS#w-1#TASK#r-1.token-1"), "sk",
            AttributeValue.fromS(SORT)))
        .build());

    TaskActivities.Results page = await(activities.list(WORKSPACE,
        new TaskActivities.Listing(TASK, null, 20)));

    assertEquals(List.of(new TaskActivity("e-2", "task.claimed.v1", "p-ana",
        Instant.parse("2026-12-10T12:00:00Z"), "corr-1", "k-2",
        EventBodies.of(CLAIMED)), TaskActivityItem.toActivity(opened())),
        page.entries());
    assertEquals(cursor(SORT), page.nextCursor());
    QueryRequest sent = dynamo.queries().get(0);
    assertFalse(sent.hasExclusiveStartKey());
    assertFalse(sent.scanIndexForward());
    assertTrue(sent.consistentRead());
    assertEquals(20, sent.limit());
    assertEquals("WS#w-1#TASK#r-1.token-1",
        sent.expressionAttributeValues().get(":partition").s());
    assertEquals("ACTIVITY#",
        sent.expressionAttributeValues().get(":prefix").s());
  }

  @Test
  void readsTheAssignmentRecordedBeforeSeveralCandidatesAsItIs() {
    String recorded = "{\"taskId\":\"r-1.token-1\","
        + "\"assignee\":\"ROLE#role-buyers\"}";
    Map<String, AttributeValue> item = new HashMap<>(claimed());
    item.put("type", AttributeValue.fromS("task.assigned.v1"));
    item.put("body", AttributeValue.fromS(recorded));
    dynamo.queryPages(QueryResponse.builder().items(List.of(item)).build());

    TaskActivities.Results page = await(activities.list(WORKSPACE,
        new TaskActivities.Listing(TASK, null, 20)));

    assertEquals("task.assigned.v1", page.entries().get(0).type());
    assertEquals(recorded, page.entries().get(0).body());
  }

  @Test
  void continuesFromTheCursorAndEndsWithoutOne() {
    dynamo.queryPages(QueryResponse.builder().items(List.of()).build());

    TaskActivities.Results page = await(activities.list(WORKSPACE,
        new TaskActivities.Listing(TASK, cursor(SORT), 20)));

    assertNull(page.nextCursor());
    Map<String, AttributeValue> start = dynamo.queries().get(0)
        .exclusiveStartKey();
    assertEquals("WS#w-1#TASK#r-1.token-1", start.get("pk").s());
    assertEquals(SORT, start.get("sk").s());
  }

  @Test
  void refusesACursorItDidNotEmit() {
    for (String cursor : List.of("%%%", cursor("TASK#r-1.token-1"),
        cursor("ACTIVITY#"))) {
      TaskActivities.Listing listing = new TaskActivities.Listing(TASK, cursor,
          20);
      TaskError refused = assertThrows(TaskError.class,
          () -> activities.list(WORKSPACE, listing));

      assertEquals(TaskError.Code.INVALID_INPUT, refused.code());
    }
  }

  @Test
  void ordersTheKeysByTheInstantAndThenByTheEventId() {
    Instant instant = Instant.parse("2026-12-10T12:00:00Z");
    String sameInstantLow = TaskTable.activity(instant, "a-1");
    String sameInstantHigh = TaskTable.activity(instant, "f-9");
    String later = TaskTable.activity(instant.plusMillis(1), "0-0");
    String earlier = TaskTable.activity(instant.minusSeconds(1), "z-9");
    List<String> keys = new ArrayList<>(
        List.of(sameInstantLow, earlier, later, sameInstantHigh));

    keys.sort(Comparator.reverseOrder());

    assertEquals(List.of(later, sameInstantHigh, sameInstantLow, earlier),
        keys);
  }
}
