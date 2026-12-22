package dev.processplatform.board.persistence;

import java.time.Clock;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.WorkspaceId;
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
      IdempotencyKey key) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(BoardTable.keyOf(BoardTable.receipt(workspace, actor, key),
            BoardTable.RECEIPT_SORT_KEY))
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
