package dev.playground.board.adapters.out.persistence;

import dev.playground.board.config.BoardConfig;
import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Clock;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;

@ApplicationScoped
public class DynamoReceipts implements Receipts {

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  DynamoReceipts(DynamoDbAsyncClient dynamo, BoardConfig config,
      Clock clock) {
    this.dynamo = dynamo;
    this.table = config.tableName();
    this.clock = clock;
  }

  @Override
  public Uni<Receipt> find(WorkspaceId workspace, Actor actor,
      IdempotencyKey key) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(BoardTable.keyOf(BoardTable.receipt(workspace, actor, key),
            BoardTable.RECEIPT))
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
