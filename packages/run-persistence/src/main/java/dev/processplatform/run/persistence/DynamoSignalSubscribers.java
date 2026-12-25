package dev.processplatform.run.persistence;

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

/**
 * Quem escuta um sinal, pelas partições das inscrições
 * ({@link SignalSubscriptionItems}), lidas até a última página.
 */
@ApplicationScoped
public class DynamoSignalSubscribers implements SignalSubscribers {

  private final PartitionReader partitions;

  public DynamoSignalSubscribers(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.partitions = new PartitionReader(dynamo, tableName);
  }

  @Override
  public Uni<List<RunId>> hearing(WorkspaceId workspace, String signalName) {
    Set<RunId> found = new LinkedHashSet<>();
    return partitions
        .itemsIn(RunTable.signalSubscribers(workspace, signalName))
        .invoke(items -> collect(found, items))
        .chain(() -> partitions
            .itemsIn(RunTable.signalSubscribers(workspace, null)))
        .invoke(items -> collect(found, items))
        .map(done -> List.copyOf(found));
  }

  private static void collect(Set<RunId> found,
      List<Map<String, AttributeValue>> items) {
    for (Map<String, AttributeValue> item : items) {
      found.add(new RunId(item.get(SignalSubscriptionItems.RUN).s()));
    }
  }
}
