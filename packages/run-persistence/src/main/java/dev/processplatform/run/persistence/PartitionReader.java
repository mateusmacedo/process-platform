package dev.processplatform.run.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * Lê uma partição de inscrições inteira, página a página e com leitura forte.
 */
final class PartitionReader {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  PartitionReader(DynamoDbAsyncClient dynamo, TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  Uni<List<Map<String, AttributeValue>>> itemsIn(String partition) {
    return itemsAfter(null, partition, new ArrayList<>());
  }

  private Uni<List<Map<String, AttributeValue>>> itemsAfter(
      Map<String, AttributeValue> last, String partition,
      List<Map<String, AttributeValue>> found) {
    return Uni.createFrom()
        .completionStage(() -> dynamo.query(pageAfter(last, partition)))
        .flatMap(page -> {
          found.addAll(page.items());
          return isLast(page)
              ? Uni.createFrom().item(found)
              : itemsAfter(page.lastEvaluatedKey(), partition, found);
        });
  }

  private static boolean isLast(QueryResponse page) {
    return !page.hasLastEvaluatedKey() || page.lastEvaluatedKey().isEmpty();
  }

  private QueryRequest pageAfter(Map<String, AttributeValue> last,
      String partition) {
    return QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk")
        .expressionAttributeValues(Map.of(":pk", RunTable.text(partition)))
        .consistentRead(true).exclusiveStartKey(last).build();
  }
}
