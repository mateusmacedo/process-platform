package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.READ;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.port.out.Tasks;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoTaskInboxTest {

  private static final TaskAssignee ANA = TaskAssignee
      .person(new PersonId("p-ana"));
  private static final TaskAssignee BUYERS = TaskAssignee
      .role(new RoleId("role-buyers"));
  private static final TaskAssignee ANYONE = TaskAssignee.anyone();
  private static final String OF_ANA = "WS#w-1#ASSIGNEE#PERSON#p-ana";
  private static final String OF_BUYERS = "WS#w-1#ASSIGNEE#ROLE#role-buyers";
  private static final String OF_ANYONE = "WS#w-1#ASSIGNEE#ANYONE";

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTasks tasks = dynamo.tasks();

  private static Map<String, AttributeValue> item(int minute,
      TaskAssignee assignee) {
    return TaskItem.of(WORKSPACE, TaskSamples
        .claimedTask(new TaskId("r-1.token-" + minute), assignee, minute),
        READ);
  }

  private static String sortKeyOf(int minute) {
    return item(minute, ANYONE).get("gsi4sk").s();
  }

  private static QueryResponse page(List<Map<String, AttributeValue>> items) {
    return QueryResponse.builder().items(items).build();
  }

  /** A página que parou antes do fim da partição, na última tarefa dela. */
  private static QueryResponse stopped(
      List<Map<String, AttributeValue>> items) {
    Map<String, AttributeValue> last = items.get(items.size() - 1);
    return QueryResponse.builder().items(items)
        .lastEvaluatedKey(Map.of("pk", last.get("pk"), "sk", last.get("sk"),
            "gsi4pk", last.get("gsi4pk"), "gsi4sk", last.get("gsi4sk")))
        .build();
  }

  private static Tasks.AssigneeListing listing(Set<TaskAssignee> assignees,
      String cursor, int limit) {
    return new Tasks.AssigneeListing(assignees, Optional.of(TaskState.OPEN),
        cursor, limit);
  }

  private static List<String> ids(Tasks.Results results) {
    List<String> ids = new ArrayList<>();
    for (HumanTask task : results.tasks()) {
      ids.add(task.id().value());
    }
    return ids;
  }

  private static String cursor(String text) {
    return Base64.getUrlEncoder().withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  private QueryRequest queryOf(String partition) {
    for (QueryRequest sent : dynamo.queries()) {
      if (sent.expressionAttributeValues().get(":partition").s()
          .equals(partition)) {
        return sent;
      }
    }
    throw new AssertionError("sem consulta da partição " + partition);
  }

  /** Onde a última consulta da partição que continuou começou. */
  private Map<String, AttributeValue> startOf(String partition) {
    List<QueryRequest> sent = dynamo.queries();
    for (int index = sent.size() - 1; index >= 0; index--) {
      QueryRequest query = sent.get(index);
      if (query.expressionAttributeValues().get(":partition").s()
          .equals(partition) && query.hasExclusiveStartKey()) {
        return query.exclusiveStartKey();
      }
    }
    throw new AssertionError("sem continuação da partição " + partition);
  }

  @Test
  void readsOnePartitionOfTheFourthIndexForEachAssignee() {
    dynamo.answersByPartition(Map.of());

    await(tasks.assigned(WORKSPACE, listing(Set.of(ANA, ANYONE), null, 20)));

    List<QueryRequest> sent = new ArrayList<>(dynamo.queries());
    sent.sort(Comparator.comparing(
        query -> query.expressionAttributeValues().get(":partition").s()));
    assertEquals(2, sent.size());
    assertEquals(OF_ANYONE,
        sent.get(0).expressionAttributeValues().get(":partition").s());
    assertEquals(OF_ANA,
        sent.get(1).expressionAttributeValues().get(":partition").s());
    assertEquals("gsi4", sent.get(0).indexName());
    assertEquals("gsi4pk = :partition AND begins_with(gsi4sk, :state)",
        sent.get(0).keyConditionExpression());
    assertEquals("open#",
        sent.get(0).expressionAttributeValues().get(":state").s());
    assertEquals(20, sent.get(0).limit());
    assertFalse(sent.get(0).hasExclusiveStartKey());
  }

  @Test
  void readsEveryStateWhenNoneIsAsked() {
    dynamo.answersByPartition(Map.of());

    await(tasks.assigned(WORKSPACE, new Tasks.AssigneeListing(Set.of(ANA),
        Optional.empty(), null, 20)));

    assertEquals("gsi4pk = :partition",
        dynamo.queries().get(0).keyConditionExpression());
  }

  @Test
  void joinsThePartitionsInTheOrderOfTheIndex() {
    dynamo.answersByPartition(Map.of(OF_ANA,
        page(List.of(item(1, ANA), item(3, ANA))), OF_ANYONE,
        page(List.of(item(2, ANYONE), item(4, ANYONE)))));

    Tasks.Results results = await(
        tasks.assigned(WORKSPACE, listing(Set.of(ANA, ANYONE), null, 20)));

    assertEquals(List.of("r-1.token-1", "r-1.token-2", "r-1.token-3",
        "r-1.token-4"), ids(results));
    assertEquals(ANA, results.tasks().get(0).assignee());
    assertNull(results.nextCursor());
  }

  @Test
  void continuesEachPartitionAfterTheLastTaskItDelivered() {
    dynamo.answersByPartition(Map.of(OF_ANA,
        page(List.of(item(1, ANA), item(3, ANA))), OF_ANYONE,
        page(List.of(item(2, ANYONE), item(4, ANYONE)))));
    Tasks.Results first = await(
        tasks.assigned(WORKSPACE, listing(Set.of(ANA, ANYONE), null, 2)));

    await(tasks.assigned(WORKSPACE,
        listing(Set.of(ANA, ANYONE), first.nextCursor(), 2)));

    assertEquals(List.of("r-1.token-1", "r-1.token-2"), ids(first));
    assertEquals(Map.of("pk", AttributeValue.fromS("WS#w-1#TASK#r-1.token-1"),
        "sk", AttributeValue.fromS("TASK"), "gsi4pk",
        AttributeValue.fromS(OF_ANA), "gsi4sk",
        AttributeValue.fromS(sortKeyOf(1))), startOf(OF_ANA));
    assertEquals(sortKeyOf(2), startOf(OF_ANYONE).get("gsi4sk").s());
  }

  @Test
  void stopsThePageWhereAPartitionStoppedBeforeItsEnd() {
    dynamo.answersByPartition(Map.of(OF_ANA,
        stopped(List.of(item(1, ANA), item(2, ANA))), OF_ANYONE,
        page(List.of(item(3, ANYONE)))));

    Tasks.Results results = await(
        tasks.assigned(WORKSPACE, listing(Set.of(ANA, ANYONE), null, 20)));

    assertEquals(List.of("r-1.token-1", "r-1.token-2"), ids(results));
    assertNotNull(results.nextCursor());
  }

  @Test
  void theEarliestStopAmongThePartitionsBoundsThePage() {
    dynamo.answersByPartition(Map.of(OF_ANA,
        stopped(List.of(item(1, ANA), item(4, ANA))), OF_ANYONE,
        stopped(List.of(item(2, ANYONE)))));

    Tasks.Results results = await(
        tasks.assigned(WORKSPACE, listing(Set.of(ANA, ANYONE), null, 20)));

    assertEquals(List.of("r-1.token-1", "r-1.token-2"), ids(results));
  }

  @Test
  void aLaterPartitionThatStopsEarlierMovesTheBoundBack() {
    dynamo.answersByPartition(Map.of(OF_ANA, stopped(List.of(item(1, ANA))),
        OF_ANYONE, stopped(List.of(item(2, ANYONE), item(3, ANYONE)))));

    Tasks.Results results = await(
        tasks.assigned(WORKSPACE, listing(Set.of(ANA, ANYONE), null, 20)));

    assertEquals(List.of("r-1.token-1"), ids(results));
  }

  @Test
  void forgetsAPartitionThatLeftAndStartsTheOneThatCameIn() {
    String previous = cursor(OF_BUYERS + "\t" + sortKeyOf(5) + "\n" + OF_ANA
        + "\t" + sortKeyOf(1));
    dynamo.answersByPartition(Map.of());

    await(tasks.assigned(WORKSPACE,
        listing(Set.of(ANA, ANYONE), previous, 20)));

    assertEquals(sortKeyOf(1), queryOf(OF_ANA).exclusiveStartKey()
        .get("gsi4sk").s());
    assertFalse(queryOf(OF_ANYONE).hasExclusiveStartKey());
    assertEquals(2, dynamo.queries().size());
  }

  @Test
  void anEmptyCursorStartsEveryPartition() {
    dynamo.answersByPartition(Map.of());

    await(tasks.assigned(WORKSPACE, listing(Set.of(BUYERS), "", 20)));

    assertFalse(queryOf(OF_BUYERS).hasExclusiveStartKey());
  }

  @Test
  void refusesACursorItDidNotEmit() {
    assertInvalid("%%%");
    assertInvalid(cursor("WS#w-2#ASSIGNEE#ANYONE\t" + sortKeyOf(1)));
    assertInvalid(cursor(OF_ANA + "\tclosed#2026#r-1.token-1"));
    assertInvalid(cursor(OF_ANA + "\topen#r-1.token-1"));
    assertInvalid(cursor(OF_ANA));
  }

  private void assertInvalid(String cursor) {
    Tasks.AssigneeListing listing = listing(Set.of(ANA), cursor, 20);
    TaskError error = assertThrows(TaskError.class,
        () -> await(tasks.assigned(WORKSPACE, listing)));
    assertEquals(TaskError.Code.INVALID_INPUT, error.code());
  }
}
