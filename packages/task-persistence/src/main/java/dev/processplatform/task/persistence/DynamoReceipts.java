package dev.processplatform.task.persistence;

import java.time.Clock;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;

@ApplicationScoped
public class DynamoReceipts implements Receipts {

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  public DynamoReceipts(DynamoDbAsyncClient dynamo, TableName tableName,
      Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.clock = clock;
  }

  @Override
  public Uni<Receipt> find(WorkspaceId workspace, Actor actor,
      IdempotencyKey key, TaskId task) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(TaskTable.keyOf(TaskTable.receipt(workspace, actor, key),
            TaskTable.taskSortKey(task)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> valid(response)
            ? ReceiptItem.toReceipt(response.item())
            : null);
  }

  private boolean valid(GetItemResponse response) {
    return response.hasItem()
        && !ReceiptItem.expired(response.item(), clock.instant());
  }
}
