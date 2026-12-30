package dev.processplatform.integration.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WebhookSubscriptions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

/**
 * As inscrições no DynamoDB. Cada escrita com recibo vai numa transação com o
 * recibo, e a condição de cada item (limite, revisão, remoção marcada) é
 * verificada pelo próprio banco (ADR 0032).
 */
@ApplicationScoped
public class DynamoWebhookSubscriptions implements WebhookSubscriptions {

  private static final String REVISION = "#revision";
  private static final String REVISION_UNCHANGED = REVISION + " = "
      + IntegrationWrites.EXPECTED_REVISION;
  private static final String REMOVAL = "#removal";
  private static final String REMOVAL_PENDING = "removalPending";

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoWebhookSubscriptions(DynamoDbAsyncClient dynamo,
      TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  @Override
  public Uni<List<WebhookSubscription>> listIn(WorkspaceId workspace) {
    QueryRequest.Builder query = QueryRequest.builder()
        .tableName(table.value())
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(
            ":pk", IntegrationTable.text(
                IntegrationTable.workspacePartition(workspace)),
            ":prefix", IntegrationTable.text(
                IntegrationTable.SUBSCRIPTION_PREFIX)))
        .consistentRead(true);
    return queryAll(query, null, new ArrayList<>())
        .map(items -> items.stream().map(WebhookItems::toSubscription)
            .toList());
  }

  @Override
  public Uni<WebhookSubscription> find(WorkspaceId workspace, WebhookId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(
            IntegrationTable.key(IntegrationTable.workspacePartition(workspace),
                IntegrationTable.subscriptionSort(id)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? WebhookItems.toSubscription(response.item())
            : null);
  }

  /**
   * WHY: o contador do limite é atualizado na mesma transação da inscrição, com
   * a condição do banco. Contar as inscrições antes de gravar deixaria duas
   * criações simultâneas passarem juntas do limite.
   */
  @Override
  public Uni<Void> add(WebhookSubscription subscription,
      IdempotencyReceipt receipt) {
    List<TransactWriteItem> writes = List.of(
        counterUpdate(subscription.workspace(), 1,
            IntegrationWrites.NOT_LIMIT_REACHED,
            Map.of(":limit", IntegrationTable.number(
                WebhookSubscription.MAX_PER_WORKSPACE))),
        put(WebhookItems.subscription(subscription),
            IntegrationWrites.RECEIPT_ABSENT, Map.of(), Map.of()),
        receiptWrite(receipt));
    return IntegrationWrites.transactWhileOpen(dynamo, table.value(),
        subscription.workspace(), writes, Map.of(
            0, () -> IntegrationError.limitReached(
                WebhookSubscription.MAX_PER_WORKSPACE),
            2, IntegrationError::idempotencyKeyReused));
  }

  @Override
  public Uni<Void> change(WebhookSubscription subscription,
      long expectedRevision, IdempotencyReceipt receipt) {
    List<TransactWriteItem> writes = List.of(
        put(WebhookItems.subscription(subscription),
            REVISION_UNCHANGED + " AND " + REMOVAL + " = :notMarked",
            Map.of(REVISION, IntegrationWrites.REVISION_ATTRIBUTE, REMOVAL,
                REMOVAL_PENDING),
            Map.of(IntegrationWrites.EXPECTED_REVISION,
                IntegrationTable.number(expectedRevision),
                ":notMarked",
                AttributeValue.builder().bool(false).build())),
        receiptWrite(receipt));
    return IntegrationWrites.transactWhileOpen(dynamo, table.value(),
        subscription.workspace(), writes, Map.of(
            0, IntegrationError::preconditionFailed,
            1, IntegrationError::idempotencyKeyReused));
  }

  @Override
  public Uni<Void> disable(WebhookSubscription next, long expectedRevision) {
    PutItemRequest request = PutItemRequest.builder()
        .tableName(table.value())
        .item(WebhookItems.subscription(next))
        .conditionExpression(REVISION_UNCHANGED)
        .expressionAttributeNames(
            Map.of(REVISION, IntegrationWrites.REVISION_ATTRIBUTE))
        .expressionAttributeValues(Map.of(
            IntegrationWrites.EXPECTED_REVISION,
            IntegrationTable.number(expectedRevision)))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWithVoid()
        .onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> IntegrationError.preconditionFailed());
  }

  @Override
  public Uni<Void> markRemoval(WebhookSubscription subscription,
      long expectedRevision) {
    UpdateItemRequest request = UpdateItemRequest.builder()
        .tableName(table.value())
        .key(IntegrationTable.key(
            IntegrationTable.workspacePartition(subscription.workspace()),
            IntegrationTable.subscriptionSort(subscription.id())))
        .updateExpression("SET " + REMOVAL + " = :marked")
        .conditionExpression("attribute_exists(pk) AND " + REVISION_UNCHANGED)
        .expressionAttributeNames(Map.of(REMOVAL, REMOVAL_PENDING,
            REVISION, IntegrationWrites.REVISION_ATTRIBUTE))
        .expressionAttributeValues(Map.of(
            ":marked", AttributeValue.builder().bool(true).build(),
            IntegrationWrites.EXPECTED_REVISION,
            IntegrationTable.number(expectedRevision)))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.updateItem(request))
        .replaceWithVoid()
        .onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> IntegrationError.preconditionFailed());
  }

  /**
   * WHY: a exclusão, a baixa da vaga e o recibo andam juntos. A inscrição só sai
   * se estiver marcada para remoção, e o segredo já foi apagado antes.
   */
  @Override
  public Uni<Void> remove(WebhookSubscription subscription,
      IdempotencyReceipt receipt) {
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(
            TransactWriteItem.builder().delete(delete -> delete
                .tableName(table.value())
                .key(IntegrationTable.key(
                    IntegrationTable
                        .workspacePartition(subscription.workspace()),
                    IntegrationTable.subscriptionSort(subscription.id())))
                .conditionExpression(REMOVAL + " = :marked")
                .expressionAttributeNames(Map.of(REMOVAL, REMOVAL_PENDING))
                .expressionAttributeValues(Map.of(":marked",
                    AttributeValue.fromBool(true))))
                .build(),
            counterUpdate(subscription.workspace(), -1, null, Map.of()),
            receiptWrite(receipt))
        .build();
    return transact(request, Map.of(
        0, IntegrationError::notFound,
        2, IntegrationError::idempotencyKeyReused));
  }

  private Uni<Void> transact(TransactWriteItemsRequest request,
      Map<Integer, Supplier<IntegrationError>> byPosition) {
    return IntegrationWrites.transact(dynamo, request, byPosition);
  }

  private TransactWriteItem receiptWrite(IdempotencyReceipt receipt) {
    return IntegrationWrites.receiptWrite(table.value(), receipt);
  }

  private TransactWriteItem put(Map<String, AttributeValue> item,
      String condition, Map<String, String> names,
      Map<String, AttributeValue> values) {
    return IntegrationWrites.put(table.value(), item, condition, names, values);
  }

  private TransactWriteItem counterUpdate(WorkspaceId workspace, long delta,
      String condition, Map<String, AttributeValue> values) {
    return IntegrationWrites.counterUpdate(table.value(),
        IntegrationTable.workspacePartition(workspace),
        IntegrationTable.COUNTER_SORT, delta, condition, values);
  }

  private Uni<List<Map<String, AttributeValue>>> queryAll(
      QueryRequest.Builder query, Map<String, AttributeValue> startKey,
      List<Map<String, AttributeValue>> found) {
    return IntegrationWrites.queryAll(dynamo, query, startKey, found);
  }
}
