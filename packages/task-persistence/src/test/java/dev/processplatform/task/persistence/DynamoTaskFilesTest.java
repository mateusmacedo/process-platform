package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.CONDITION_FAILED;
import static dev.processplatform.task.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.task.persistence.MockedDynamo.NONE;
import static dev.processplatform.task.persistence.MockedDynamo.NOW;
import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.MockedDynamo.canceled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.outbox.WriteDisputeLines;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.FileLocation;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;

class DynamoTaskFilesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final TaskId TASK = new TaskId("r.t");
  private static final TaskFile FILE = new TaskFile(
      new FileLocation(WORKSPACE, TASK, "f-1"), "f-contract", "a.pdf",
      "application/pdf", 3, new PersonId("p-ana"), "hash", NOW);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTaskFiles files = new DynamoTaskFiles(dynamo.client,
      CONFIG);

  private void writes(RuntimeException... failures) {
    var stub = when(dynamo.client
        .transactWriteItems(any(TransactWriteItemsRequest.class)));
    for (RuntimeException failure : failures) {
      stub = stub.thenReturn(CompletableFuture.failedFuture(failure));
    }
    stub.thenReturn(CompletableFuture
        .completedFuture(TransactWriteItemsResponse.builder().build()));
  }

  private List<TransactWriteItem> written() {
    ArgumentCaptor<TransactWriteItemsRequest> request = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(dynamo.client).transactWriteItems(request.capture());
    return request.getValue().transactItems();
  }

  @Test
  void writesTheRecordAndTheCounterTogether() {
    writes();

    assertTrue(await(files.add(FILE)));

    List<TransactWriteItem> items = written();
    assertEquals("WS#w-1#TASK#r.t",
        items.get(0).put().item().get("pk").s());
    assertEquals("FILE#f-1", items.get(0).put().item().get("sk").s());
    assertEquals(Long.toString(NOW.getEpochSecond()),
        items.get(0).put().item().get("expiresAt").n());
    assertEquals("attribute_not_exists(pk)",
        items.get(0).put().conditionExpression());
    assertEquals("FILES", items.get(1).update().key().get("sk").s());
    assertEquals("50", items.get(1).update().expressionAttributeValues()
        .get(":max").n());
  }

  @Test
  void anExistingRecordIsNotWrittenAgain() {
    writes(canceled(CONDITION_FAILED, NONE));

    assertFalse(await(files.add(FILE)));
  }

  @Test
  void aFullTaskRefusesTheFile() {
    writes(canceled(NONE, CONDITION_FAILED));

    TaskError error = assertThrows(TaskError.class,
        () -> await(files.add(FILE)));

    assertEquals(TaskError.Code.TOO_MANY_FILES, error.code());
  }

  @Test
  void retriesAConcurrentWriteAndGivesUpAsAConflict() {
    writes(canceled(NONE, "TransactionConflict"));
    assertTrue(await(files.add(FILE)));
    verify(dynamo.client, times(2))
        .transactWriteItems(any(TransactWriteItemsRequest.class));

    var conflict = canceled(NONE, "TransactionConflict");
    writes(conflict, conflict, conflict);
    TaskError error = assertThrows(TaskError.class,
        () -> await(files.add(FILE)));

    assertEquals(TaskError.Code.CONFLICT, error.code());
  }

  @Test
  void tellsTheConcurrentWriteItRepeatedAndTheOneItGaveUp() {
    WriteDisputeLines disputes = mock(WriteDisputeLines.class);
    DynamoTaskFiles told = new DynamoTaskFiles(dynamo.client, CONFIG,
        disputes);
    Map<String, String> ids = Map.of("workspaceId", "w-1", "taskId", "r.t",
        "fileId", "f-1");
    var conflict = canceled(NONE, "TransactionConflict");

    writes(conflict);
    await(told.add(FILE));
    writes(conflict, conflict, conflict);
    assertThrows(TaskError.class, () -> await(told.add(FILE)));

    verify(disputes).ended(ids, 2, false);
    verify(disputes).ended(ids, 3, true);
  }

  @Test
  void readsBackTheFilesOfTheTask() {
    writes();
    await(files.add(FILE));
    QueryResponse stored = QueryResponse.builder()
        .items(written().get(0).put().item()).build();
    when(dynamo.client.query(any(QueryRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(stored));

    assertEquals(List.of(FILE), await(files.of(WORKSPACE, TASK)));
  }
}
