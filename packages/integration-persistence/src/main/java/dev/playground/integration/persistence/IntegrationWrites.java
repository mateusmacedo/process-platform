package dev.playground.integration.persistence;

import dev.playground.integration.core.IntegrationError;
import dev.playground.integration.core.domain.model.IdempotencyReceipt;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * As escritas e leituras que as integrações de entrada e os webhooks dividem:
 * a transação com o recibo, o contador do limite e a leitura paginada.
 */
final class IntegrationWrites {

  static final String COUNT = "#count";
  static final String RECEIPT_ABSENT = "attribute_not_exists(pk)";
  static final String NOT_LIMIT_REACHED = "attribute_not_exists(#count) OR #count < :limit";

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
            (TransactionCanceledException) failure, byPosition));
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
