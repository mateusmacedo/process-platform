package dev.processplatform.integration.persistence;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * As escritas e leituras que as integrações de entrada e os webhooks dividem:
 * a transação com o recibo, o contador do limite e a leitura paginada.
 */
final class IntegrationWrites {

  static final String COUNT = "#count";
  static final String RECEIPT_ABSENT = "attribute_not_exists(pk)";
  static final String REVISION_ATTRIBUTE = "revision";
  static final String EXPECTED_REVISION = ":expected";
  static final String NOT_LIMIT_REACHED = "attribute_not_exists(#count) OR #count < :limit";

  private static final String CONFLICT = "TransactionConflict";
  private static final Duration CONFLICT_BACKOFF = Duration.ofMillis(50);
  private static final Duration CONFLICT_MAX_BACKOFF = Duration.ofMillis(400);
  private static final int CONFLICT_RETRIES = 3;

  private IntegrationWrites() {
  }

  static Uni<Void> transact(DynamoDbAsyncClient dynamo,
      TransactWriteItemsRequest request,
      Map<Integer, Supplier<IntegrationError>> byPosition) {
    return Uni.createFrom().completionStage(
        () -> dynamo.transactWriteItems(request))
        .replaceWithVoid()
        .onFailure(TransactionCanceledException.class)
        .transform(failure -> DynamoRefusals.refusal(
            failure, byPosition));
  }

  /**
   * Grava só enquanto o workspace não tem a marca de excluído. A marca ausente
   * entra como o último item, e a recusa dela vale antes de qualquer outra.
   *
   * <p>
   * WHY: a conferência trava o item da marca, e duas gravações simultâneas do
   * mesmo workspace podem se cancelar por conflito. O cancelamento não grava
   * nada, então a transação é repetida.
   */
  static Uni<Void> transactWhileOpen(DynamoDbAsyncClient dynamo, String table,
      WorkspaceId workspace, List<TransactWriteItem> writes,
      Map<Integer, Supplier<IntegrationError>> byPosition) {
    List<TransactWriteItem> guarded = new ArrayList<>(writes);
    guarded.add(openWorkspace(table, workspace));
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(guarded).build();
    return Uni.createFrom().completionStage(
        () -> dynamo.transactWriteItems(request))
        .replaceWithVoid()
        .onFailure(IntegrationWrites::conflicted)
        .retry().withBackOff(CONFLICT_BACKOFF, CONFLICT_MAX_BACKOFF)
        .atMost(CONFLICT_RETRIES)
        .onFailure(TransactionCanceledException.class)
        .transform(failure -> openRefusal(
            failure, writes.size(), byPosition));
  }

  private static TransactWriteItem openWorkspace(String table,
      WorkspaceId workspace) {
    return TransactWriteItem.builder()
        .conditionCheck(check -> check.tableName(table)
            .key(DynamoWorkspaceClosures.key(workspace))
            .conditionExpression(RECEIPT_ABSENT))
        .build();
  }

  private static boolean conflicted(Throwable failure) {
    return failure instanceof TransactionCanceledException canceled
        && canceled.cancellationReasons().stream()
            .anyMatch(reason -> CONFLICT.equals(reason.code()));
  }

  private static Throwable openRefusal(TransactionCanceledException canceled,
      int markPosition, Map<Integer, Supplier<IntegrationError>> byPosition) {
    if (DynamoRefusals.conditionFailed(canceled, markPosition)) {
      return IntegrationError.workspaceDeletedOnWrite();
    }
    return DynamoRefusals.refusal(canceled, byPosition);
  }

  static TransactWriteItem receiptWrite(String table,
      IdempotencyReceipt receipt) {
    return TransactWriteItem.builder()
        .put(IntegrationTable.receiptPut(table, receipt)).build();
  }

  static TransactWriteItem put(String table, Map<String, AttributeValue> item,
      String condition, Map<String, String> names,
      Map<String, AttributeValue> values) {
    return TransactWriteItem.builder().put(putBuilder -> {
      putBuilder.tableName(table).item(item).conditionExpression(condition);
      if (!names.isEmpty()) {
        putBuilder.expressionAttributeNames(names);
      }
      if (!values.isEmpty()) {
        putBuilder.expressionAttributeValues(values);
      }
    }).build();
  }

  /**
   * WHY: o contador fica numa linha própria da partição do workspace, e a
   * condição do banco é que recusa a criação além do limite na mesma transação.
   */
  static TransactWriteItem counterUpdate(String table, String partition,
      String counterSort, long delta, String condition,
      Map<String, AttributeValue> values) {
    return TransactWriteItem.builder().update(updateBuilder -> {
      updateBuilder.tableName(table)
          .key(IntegrationTable.key(partition, counterSort))
          .updateExpression("ADD " + COUNT + " :delta")
          .expressionAttributeNames(Map.of(COUNT, "count"))
          .expressionAttributeValues(withDelta(values, delta));
      if (condition != null) {
        updateBuilder.conditionExpression(condition);
      }
    }).build();
  }

  static Uni<List<Map<String, AttributeValue>>> queryAll(
      DynamoDbAsyncClient dynamo, QueryRequest.Builder query,
      Map<String, AttributeValue> startKey,
      List<Map<String, AttributeValue>> found) {
    QueryRequest request = startKey == null
        ? query.build()
        : query.exclusiveStartKey(startKey).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .flatMap(response -> {
          found.addAll(response.items());
          if (response.hasLastEvaluatedKey()
              && !response.lastEvaluatedKey().isEmpty()) {
            return queryAll(dynamo, query, response.lastEvaluatedKey(), found);
          }
          return Uni.createFrom().item(found);
        });
  }

  static Uni<List<Map<String, AttributeValue>>> queryAll(
      DynamoDbAsyncClient dynamo, QueryRequest.Builder query) {
    return queryAll(dynamo, query, null, new ArrayList<>());
  }

  private static Map<String, AttributeValue> withDelta(
      Map<String, AttributeValue> values, long delta) {
    Map<String, AttributeValue> all = new HashMap<>(values);
    all.put(":delta", IntegrationTable.number(delta));
    return all;
  }
}
