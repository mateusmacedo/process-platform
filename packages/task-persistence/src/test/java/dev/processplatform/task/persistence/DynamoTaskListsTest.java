package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.READ;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.port.out.Tasks;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

class DynamoTaskListsTest {

  private static final BoardId BOARD = new BoardId("b-1");

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTasks tasks = dynamo.tasks();

  private static Map<String, AttributeValue> lastKey(String index,
      String partition, String sort) {
    return Map.of("pk", AttributeValue.fromS("WS#w-1#TASK#r-1.token-1"), "sk",
        AttributeValue.fromS("TASK"), index + "pk",
        AttributeValue.fromS(partition), index + "sk",
        AttributeValue.fromS(sort));
  }

  private static Tasks.Listing listing(Optional<TaskState> state,
      Optional<BoardId> board, String cursor) {
    return new Tasks.Listing(state, board, cursor, 20);
  }

  @Test
  void readsTheOpenTasksOfTheWorkspaceFromTheFirstIndex() {
    dynamo.queryPages(new QueryResponse[]{QueryResponse.builder()
        .items(List.of(TaskItem.of(WORKSPACE, TaskSamples.openTask(), READ)))
        .build()});

    Tasks.Results results = await(tasks.list(WORKSPACE,
        listing(Optional.of(TaskState.OPEN), Optional.empty(), null)));

    assertEquals(
        List.of(TaskItem.toTask(
            TaskItem.of(WORKSPACE, TaskSamples.openTask(), READ))),
        results.tasks());
    assertNull(results.nextCursor());
    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi1", sent.indexName());
    assertEquals("gsi1pk = :partition AND begins_with(gsi1sk, :state)",
        sent.keyConditionExpression());
    assertEquals("WS#w-1#TASKS",
        sent.expressionAttributeValues().get(":partition").s());
    assertEquals("open#", sent.expressionAttributeValues().get(":state").s());
    assertEquals(20, sent.limit());
    assertFalse(sent.hasExclusiveStartKey());
  }

  @Test
  void readsEveryStateOfTheBoardFromTheSecondIndex() {
    dynamo.queryPages(QueryResponse.builder().build());

    await(tasks.list(WORKSPACE,
        listing(Optional.empty(), Optional.of(BOARD), null)));

    QueryRequest sent = dynamo.queries().get(0);
    assertEquals("gsi2", sent.indexName());
    assertEquals("gsi2pk = :partition", sent.keyConditionExpression());
    assertEquals("WS#w-1#BOARD#b-1#TASKS",
        sent.expressionAttributeValues().get(":partition").s());
  }

  @Test
  void continuesFromTheCursorOfThePreviousPage() {
    Map<String, AttributeValue> last = lastKey("gsi2",
        "WS#w-1#BOARD#b-1#TASKS",
        "open#2026-12-10T09:30:00.500000000Z#r-1.token-1");
    dynamo.queryPages(QueryResponse.builder().lastEvaluatedKey(last).build(),
        QueryResponse.builder().build());
    Tasks.Listing first = listing(Optional.of(TaskState.OPEN),
        Optional.of(BOARD), null);

    String cursor = await(tasks.list(WORKSPACE, first)).nextCursor();
    await(tasks.list(WORKSPACE, listing(Optional.of(TaskState.OPEN),
        Optional.of(BOARD), cursor)));

    assertEquals(last, dynamo.queries().get(1).exclusiveStartKey());
  }

  @Test
  void refusesACursorThatIsNotText() {
    TaskError error = assertThrows(TaskError.class,
        () -> await(tasks.list(WORKSPACE,
            listing(Optional.empty(), Optional.empty(), "%%%"))));

    assertEquals(TaskError.Code.INVALID_INPUT, error.code());
    assertEquals("O cursor da página é inválido.", error.getMessage());
  }

  @Test
  void refusesTheCursorOfAnotherList() {
    TaskListing board = TaskListing.of(WORKSPACE,
        listing(Optional.empty(), Optional.of(BOARD), null));
    String ofTheBoard = board.cursorAfter(lastKey("gsi2",
        "WS#w-1#BOARD#b-1#TASKS", "open#2026#r-1.token-1"));

    assertInvalid(listing(Optional.empty(), Optional.empty(), ofTheBoard));
    assertInvalid(listing(Optional.of(TaskState.CLOSED), Optional.of(BOARD),
        ofTheBoard));
  }

  @Test
  void refusesACursorWithAnotherShape() {
    String shapeless = Base64.getUrlEncoder()
        .encodeToString("WS#w-1#TASKS".getBytes(StandardCharsets.UTF_8));

    assertInvalid(listing(Optional.empty(), Optional.empty(), shapeless));
  }

  private void assertInvalid(Tasks.Listing listing) {
    TaskError error = assertThrows(TaskError.class,
        () -> await(tasks.list(WORKSPACE, listing)));
    assertEquals(TaskError.Code.INVALID_INPUT, error.code());
  }
}
