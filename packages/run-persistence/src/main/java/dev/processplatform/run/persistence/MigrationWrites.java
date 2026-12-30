package dev.processplatform.run.persistence;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.outbox.IdempotencyRecord;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.run.core.RunError;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * NOTE: a gravação dos registros de migração usa só {@code PutItem} e confere
 * a revisão anterior, porque o papel do {@code run-worker} não tem
 * {@code UpdateItem} (o IAM do serviço). A revisão zero é a criação.
 */
final class MigrationWrites {

  private static final String ABSENT = "attribute_not_exists(pk)";
  private static final String PREVIOUS_REVISION = "#revision = :revision";
  private static final String CHANGED = "O registro de migração mudou desde a"
      + " leitura. Recarregue e tente de novo.";

  private MigrationWrites() {
  }

  /**
   * Grava o item sobre a revisão anterior à dele; a revisão zero só cria o
   * item, que ainda não pode existir.
   */
  static PutItemRequest over(String table, Map<String, AttributeValue> image,
      long revision) {
    PutItemRequest.Builder request = PutItemRequest.builder().tableName(table)
        .item(image);
    if (revision == 0) {
      return request.conditionExpression(ABSENT).build();
    }
    return request.conditionExpression(PREVIOUS_REVISION)
        .expressionAttributeNames(Map.of("#revision", "revision"))
        .expressionAttributeValues(
            Map.of(":revision", RunTable.number(revision - 1)))
        .build();
  }

  /**
   * Grava o item e o recibo numa transação só; qualquer das condições recusada
   * vira conflito, e quem tem a chave relê o recibo.
   */
  static Uni<Void> withReceipt(DynamoDbAsyncClient dynamo,
      PutItemRequest change, NewReceipt receipt, Instant at) {
    PutItemRequest kept = MigrationReceiptItem
        .put(change.tableName(), receipt, at).build();
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(
            TransactWriteItem.builder().put(put -> put
                .tableName(change.tableName()).item(change.item())
                .conditionExpression(change.conditionExpression())
                .expressionAttributeNames(change.hasExpressionAttributeNames()
                    ? change.expressionAttributeNames()
                    : null)
                .expressionAttributeValues(
                    change.hasExpressionAttributeValues()
                        ? change.expressionAttributeValues()
                        : null))
                .build(),
            TransactWriteItem.builder().put(put -> put
                .tableName(kept.tableName()).item(kept.item())
                .conditionExpression(IdempotencyRecord.ABSENT_OR_EXPIRED)
                .expressionAttributeNames(IdempotencyRecord.conditionNames())
                .expressionAttributeValues(
                    IdempotencyRecord.conditionValues(at)))
                .build())
        .build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .onFailure(TransactionCanceledException.class)
        .transform(failure -> RunError.conflict(CHANGED))
        .replaceWithVoid();
  }

  /** Grava o item; a condição recusada vira conflito de revisão. */
  static Uni<Void> conditional(DynamoDbAsyncClient dynamo,
      PutItemRequest request) {
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> RunError.conflict(CHANGED))
        .replaceWithVoid();
  }

  /** Todos os itens da partição que a consulta devolve, página por página. */
  static Uni<List<Map<String, AttributeValue>>> allItems(
      DynamoDbAsyncClient dynamo, QueryRequest.Builder query) {
    return pages(dynamo, query, null, new ArrayList<>());
  }

  private static Uni<List<Map<String, AttributeValue>>> pages(
      DynamoDbAsyncClient dynamo, QueryRequest.Builder query,
      Map<String, AttributeValue> startKey,
      List<Map<String, AttributeValue>> found) {
    QueryRequest request = startKey == null
        ? query.build()
        : query.exclusiveStartKey(startKey).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .onItem().transformToUni(response -> {
          found.addAll(response.items());
          if (!response.hasLastEvaluatedKey()
              || response.lastEvaluatedKey().isEmpty()) {
            return Uni.createFrom().item(found);
          }
          return pages(dynamo, query, response.lastEvaluatedKey(), found);
        });
  }
}
