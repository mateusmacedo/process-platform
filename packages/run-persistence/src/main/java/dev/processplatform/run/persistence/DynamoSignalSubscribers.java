package dev.processplatform.run.persistence;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.SignalSubscribers;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * Quem escuta um sinal, pelas partições das inscrições
 * ({@link SignalSubscriptionItems}), lidas até a última página.
 */
@ApplicationScoped
public class DynamoSignalSubscribers implements SignalSubscribers {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  public DynamoSignalSubscribers(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<List<RunId>> hearing(WorkspaceId workspace, String signalName) {
    Set<RunId> found = new LinkedHashSet<>();
    return readInto(found,
        RunTable.signalSubscribers(workspace, signalName), null)
        .flatMap(done -> readInto(found,
            RunTable.signalSubscribers(workspace, null), null))
        .map(done -> List.copyOf(new ArrayList<>(found)));
  }

  private Uni<Void> readInto(Set<RunId> found, String partition,
      Map<String, AttributeValue> after) {
    return Uni.createFrom()
        .completionStage(() -> dynamo.query(query(partition, after)))
        .flatMap(response -> {
          collect(found, response);
          if (!response.hasLastEvaluatedKey()
              || response.lastEvaluatedKey().isEmpty()) {
            return Uni.createFrom().voidItem();
          }
          return readInto(found, partition, response.lastEvaluatedKey());
        });
  }

  private static void collect(Set<RunId> found, QueryResponse response) {
    for (Map<String, AttributeValue> item : response.items()) {
      found.add(new RunId(item.get(SignalSubscriptionItems.RUN).s()));
    }
  }

  private QueryRequest query(String partition,
      Map<String, AttributeValue> after) {
    return QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk")
        .expressionAttributeValues(Map.of(":pk", RunTable.text(partition)))
        .consistentRead(true).exclusiveStartKey(after).build();
  }
}
