package dev.processplatform.run.persistence;

import java.util.List;

import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageWaits;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;

/**
 * Quem espera uma mensagem, pela partição das inscrições dela
 * ({@link MessageSubscriptionItems}), lida até a última página.
 */
@ApplicationScoped
public class DynamoMessageWaits implements MessageWaits {

  private final PartitionReader partitions;

  public DynamoMessageWaits(DynamoDbAsyncClient dynamo, TableName tableName) {
    this.partitions = new PartitionReader(dynamo, tableName);
  }

  @Override
  public Uni<List<Candidate<MessageTarget>>> awaiting(WorkspaceId workspace,
      String messageName) {
    return partitions
        .itemsIn(RunTable.messageSubscribers(workspace, messageName))
        .map(items -> items.stream()
            .map(MessageSubscriptionItems::candidateOf).toList());
  }
}
