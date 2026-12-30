package dev.processplatform.assistance.persistence;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;

/**
 * A gravação que só vale com o espaço aberto: a conferência da marca de exclusão
 * vai na mesma transação do item (ADR 0046).
 */
final class OpenWorkspaceWrites {

  enum Outcome {
    WRITTEN,
    ITEM_REFUSED,
    WORKSPACE_CLOSED
  }

  private static final int MARK_POSITION = 0;

  private OpenWorkspaceWrites() {
  }

  static Uni<Outcome> put(DynamoDbAsyncClient dynamo, TableName table,
      WorkspaceId workspace, Put... puts) {
    TransactWriteItem open = TransactWriteItem.builder()
        .conditionCheck(check -> check.tableName(table.value())
            .key(AssistanceTable.closedKey(workspace))
            .conditionExpression("attribute_not_exists(pk)"))
        .build();
    List<TransactWriteItem> items = new ArrayList<>();
    items.add(open);
    for (Put put : puts) {
      items.add(TransactWriteItem.builder().put(put).build());
    }
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(items).build();
    return Transactions
        .retryingConflicts(Uni.createFrom()
            .completionStage(() -> dynamo.transactWriteItems(request)))
        .replaceWith(Outcome.WRITTEN).onFailure(Transactions::isRefused)
        .recoverWithItem(OpenWorkspaceWrites::refusal);
  }

  private static Outcome refusal(Throwable failure) {
    return Transactions.isRefusedAt(failure, MARK_POSITION)
        ? Outcome.WORKSPACE_CLOSED
        : Outcome.ITEM_REFUSED;
  }
}
