package dev.processplatform.process.adapters.out.persistence;

import java.time.Clock;

import dev.processplatform.process.core.domain.model.IdempotencyKey;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Receipt;
import dev.processplatform.process.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;

/**
 * Lê o recibo da chave com leitura forte; o recibo vencido não vale, ainda
 * que o TTL do DynamoDB não o tenha apagado (ADR 0032).
 */
@ApplicationScoped
public class DynamoReceipts implements Receipts {

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  DynamoReceipts(DynamoDbAsyncClient dynamo, TableName table, Clock clock) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.clock = clock;
  }

  @Override
  public Uni<Receipt> find(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.keyOf(ProcessTable.receipt(workspace, actor, key),
            ProcessTable.RECEIPT_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            && !ReceiptItems.expired(response.item(), clock.instant())
                ? ReceiptItems.toReceipt(response.item())
                : null);
  }
}
