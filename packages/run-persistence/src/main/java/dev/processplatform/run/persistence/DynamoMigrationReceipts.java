package dev.processplatform.run.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.port.out.MigrationReceipts;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/** Os recibos das gravações de migração, na tabela das execuções. */
@ApplicationScoped
public class DynamoMigrationReceipts implements MigrationReceipts {

  private static final String IN_USE = "A chave de idempotência já tem um"
      + " resultado.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final Clock clock;

  @Inject
  public DynamoMigrationReceipts(DynamoDbAsyncClient dynamo,
      TableName tableName, Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.clock = clock;
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(MigrationReceiptItem.key(scope)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            && !IdempotencyRecord.expired(response.item(), clock.instant())
                ? MigrationReceiptItem.toReceipt(response.item())
                : null);
  }

  @Override
  public Uni<Void> record(NewReceipt receipt, Instant at) {
    PutItemRequest request = MigrationReceiptItem.put(table, receipt, at)
        .conditionExpression(IdempotencyRecord.ABSENT_OR_EXPIRED)
        .expressionAttributeNames(IdempotencyRecord.conditionNames())
        .expressionAttributeValues(IdempotencyRecord.conditionValues(at))
        .build();
    return written(request);
  }

  @Override
  public Uni<Void> complete(NewReceipt receipt, Instant at) {
    PutItemRequest request = MigrationReceiptItem.put(table, receipt, at)
        .conditionExpression("requestHash = :hash")
        .expressionAttributeValues(Map.of(":hash",
            AttributeValue.fromS(receipt.requestHash())))
        .build();
    return written(request);
  }

  private Uni<Void> written(PutItemRequest request) {
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> RunError.conflict(IN_USE))
        .replaceWithVoid();
  }
}
