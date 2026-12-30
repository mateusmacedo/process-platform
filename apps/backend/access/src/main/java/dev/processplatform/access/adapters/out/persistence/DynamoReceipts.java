package dev.processplatform.access.adapters.out.persistence;

import java.time.Instant;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.domain.port.out.CommandReceipts;
import dev.processplatform.access.core.domain.port.out.ReceiptContended;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.outbox.IdempotencyRecord;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.document.EnhancedDocument;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.TransactionConflictException;

/**
 * NOTE: a leitura do recibo é forte, porque a repetição chega logo depois da
 * gravação, e o vencido que o TTL ainda não apagou conta como ausente.
 */
@ApplicationScoped
public class DynamoReceipts implements CommandReceipts {

  private final DynamoDbAsyncTable<EnhancedDocument> receipts;

  DynamoReceipts(DynamoDbEnhancedAsyncClient client, AccessConfig config) {
    this.receipts = client.table(config.tableName(), AccessTable.DOCUMENTS);
  }

  @Override
  public Uni<Receipt> find(ReceiptScope scope) {
    GetItemEnhancedRequest strong = GetItemEnhancedRequest.builder()
        .key(AccessTable.receipt(scope)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> receipts.getItem(strong))
        .map(DynamoReceipts::live);
  }

  @Override
  public Uni<Void> save(NewReceipt receipt) {
    Instant now = Instant.now();
    PutItemEnhancedRequest<EnhancedDocument> ifFree = PutItemEnhancedRequest
        .builder(EnhancedDocument.class)
        .item(ReceiptWrites.document(receipt, now))
        .conditionExpression(ReceiptWrites.absentOrExpired(now)).build();
    return Uni.createFrom().completionStage(() -> receipts.putItem(ifFree))
        .onFailure(failure -> failure instanceof ConditionalCheckFailedException
            || failure instanceof TransactionConflictException)
        .transform(ReceiptContended::new);
  }

  private static Receipt live(EnhancedDocument document) {
    if (document == null) {
      return null;
    }
    Map<String, AttributeValue> item = document.toMap();
    if (IdempotencyRecord.expired(item, Instant.now())) {
      return null;
    }
    return new Receipt(IdempotencyRecord.requestHash(item),
        ReceiptImages.result(
            IdempotencyRecord.outcome(item), IdempotencyRecord.result(item)));
  }
}
