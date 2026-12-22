package dev.processplatform.integration.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryPage;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * As entregas no DynamoDB, na partição da inscrição. O reenvio troca o estado
 * com uma condição no próprio item: só reagenda quem já terminou.
 */
@ApplicationScoped
public class DynamoWebhookDeliveries implements WebhookDeliveries {

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoWebhookDeliveries(DynamoDbAsyncClient dynamo, TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  @Override
  public Uni<DeliveryPage> page(WorkspaceId workspace, WebhookId webhook,
      String cursor, int limit) {
    String partition = IntegrationTable.deliveryPartition(workspace, webhook);
    QueryRequest.Builder query = QueryRequest.builder()
        .tableName(table.value())
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(
            ":pk", IntegrationTable.text(partition),
            ":prefix", IntegrationTable.text(
                IntegrationTable.DELIVERY_PREFIX)))
        .scanIndexForward(false)
        .limit(limit);
    if (cursor != null && !cursor.isEmpty()) {
      query.exclusiveStartKey(WebhookCursors.decode(cursor, partition));
    }
    return Uni.createFrom().completionStage(() -> dynamo.query(query.build()))
        .map(response -> new DeliveryPage(
            response.items().stream().map(WebhookItems::toDelivery).toList(),
            response.hasLastEvaluatedKey()
                && !response.lastEvaluatedKey().isEmpty()
                    ? WebhookCursors.encode(response.lastEvaluatedKey())
                    : ""));
  }

  @Override
  public Uni<WebhookDelivery> find(WorkspaceId workspace, WebhookId webhook,
      DeliveryId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(IntegrationTable.key(
            IntegrationTable.deliveryPartition(workspace, webhook),
            IntegrationTable.deliverySort(id)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? WebhookItems.toDelivery(response.item())
            : null);
  }

  /**
   * WHY: a entrega e o recibo são gravados na mesma transação, e a condição do
   * estado só aceita o que já terminou. Dois reenvios que chegam juntos, ou um
   * reenvio com tentativa em andamento, não passam.
   */
  @Override
  public Uni<Void> reschedule(WebhookDelivery redelivery,
      IdempotencyReceipt receipt) {
    Map<String, AttributeValue> values = Map.of(
        ":delivered", IntegrationTable.text(DeliveryState.DELIVERED.value()),
        ":failed", IntegrationTable.text(DeliveryState.FAILED.value()));
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(
            TransactWriteItem.builder().put(Put.builder()
                .tableName(table.value())
                .item(WebhookItems.delivery(redelivery))
                .conditionExpression("attribute_exists(pk) AND (#state = "
                    + ":delivered OR #state = :failed)")
                .expressionAttributeNames(Map.of("#state", "state"))
                .expressionAttributeValues(values)
                .build()).build(),
            TransactWriteItem.builder()
                .put(IntegrationTable.receiptPut(table.value(), receipt))
                .build())
        .build();
    return Uni.createFrom().completionStage(
        () -> dynamo.transactWriteItems(request))
        .replaceWithVoid()
        .onFailure(TransactionCanceledException.class)
        .transform(failure -> DynamoRefusals.refusal(
            (TransactionCanceledException) failure, Map.of(
                0, IntegrationError::deliveryInProgress,
                1, IntegrationError::idempotencyKeyReused)));
  }

  /**
   * WHY: a condição de inexistência da chave faz a segunda gravação do mesmo
   * evento falhar sem efeito; o id derivado do par (inscrição, evento) é o que
   * torna as duas gravações a mesma.
   */
  @Override
  public Uni<Boolean> createIfAbsent(WebhookDelivery delivery) {
    PutItemRequest request = PutItemRequest.builder()
        .tableName(table.value())
        .item(WebhookItems.delivery(delivery))
        .conditionExpression("attribute_not_exists(pk)")
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(Boolean.TRUE)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(Boolean.FALSE);
  }

  /**
   * WHY: a condição compara o estado, a contagem e o instante que a tentativa
   * leu. Quem chega depois, com a mesma leitura velha, perde sem efeito; é o que
   * impede duas tentativas de andarem juntas e de gravarem o resultado em cima
   * uma da outra.
   */
  @Override
  public Uni<Boolean> replace(WebhookDelivery expected, WebhookDelivery next) {
    PutItemRequest request = PutItemRequest.builder()
        .tableName(table.value())
        .item(WebhookItems.delivery(next))
        .conditionExpression("attribute_exists(pk) AND #state = :state"
            + " AND #attempts = :attempts AND #nextAttemptAt = :nextAttemptAt")
        .expressionAttributeNames(Map.of(
            "#state", "state",
            "#attempts", "attempts",
            "#nextAttemptAt", "nextAttemptAt"))
        .expressionAttributeValues(Map.of(
            ":state", IntegrationTable.text(expected.state().value()),
            ":attempts", IntegrationTable.number(expected.attempts()),
            ":nextAttemptAt", IntegrationTable.text(IntegrationTable.instant(
                expected.nextAttemptAt()))))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(Boolean.TRUE)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(Boolean.FALSE);
  }

  /**
   * As entregas abertas com a próxima tentativa até o instante, pelo índice da
   * agenda. O índice guarda as chaves só enquanto a entrega está aberta, então
   * a leitura não traz entrega já terminada.
   */
  @Override
  public Uni<List<WebhookDelivery>> due(Instant now, int limit) {
    QueryRequest request = QueryRequest.builder()
        .tableName(table.value())
        .indexName(IntegrationTable.SCHEDULE_INDEX)
        .keyConditionExpression(IntegrationTable.SCHEDULE_PARTITION
            + " = :partition AND " + IntegrationTable.SCHEDULE_SORT
            + " <= :now")
        .expressionAttributeValues(Map.of(
            ":partition", IntegrationTable.text(
                IntegrationTable.SCHEDULE_VALUE),
            ":now", IntegrationTable.text(IntegrationTable.instant(now))))
        .limit(limit)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .map(response -> response.items().stream()
            .map(WebhookItems::toDelivery)
            .toList());
  }
}
