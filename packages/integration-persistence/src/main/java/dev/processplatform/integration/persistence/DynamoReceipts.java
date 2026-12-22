package dev.processplatform.integration.persistence;

import java.time.Instant;

import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Receipts;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;

/**
 * Lê o recibo com leitura forte. Um recibo vencido não vale, mesmo que o TTL do
 * DynamoDB ainda não o tenha apagado (ADR 0032).
 */
@ApplicationScoped
public class DynamoReceipts implements Receipts {

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoReceipts(DynamoDbAsyncClient dynamo, TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  @Override
  public Uni<IdempotencyReceipt> find(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, Instant now) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(
            IntegrationTable.key(IntegrationTable.workspacePartition(workspace),
                IntegrationTable.receiptSort(actor, key)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> {
          if (!response.hasItem()) {
            return null;
          }
          IdempotencyReceipt receipt = WebhookItems.toReceipt(response.item());
          return receipt.expiresAt().isAfter(now) ? receipt : null;
        });
  }
}
