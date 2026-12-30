package dev.processplatform.run.persistence;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;

/**
 * Os lotes de migração na partição própria. O lote não tem revisão no
 * modelo, então a gravação é um {@code PutItem} sem condição.
 */
@ApplicationScoped
public class DynamoMigrationBatches implements MigrationBatches {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  @Inject
  public DynamoMigrationBatches(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Optional<MigrationBatch>> find(WorkspaceId workspace,
      MigrationBatchId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(RunTable.keyOf(MigrationItems.batches(workspace, id),
            MigrationItems.BATCH_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? Optional.of(MigrationItems.batchOf(response.item()))
            : Optional.<MigrationBatch>empty());
  }

  /**
   * WHY: o cabeçalho confere a revisão lida, para o cancelamento de dois
   * pedidos ao mesmo tempo não se sobrescrever.
   */
  @Override
  public Uni<MigrationBatch> save(WorkspaceId workspace, MigrationBatch batch) {
    return MigrationWrites.conditional(dynamo, MigrationWrites.over(table,
        MigrationItems.batchImage(workspace, batch),
        batch.revision().value())).replaceWith(batch);
  }

  @Override
  public Uni<MigrationBatch> save(WorkspaceId workspace, MigrationBatch batch,
      NewReceipt receipt, Instant at) {
    return MigrationWrites.withReceipt(dynamo, MigrationWrites.over(table,
        MigrationItems.batchImage(workspace, batch),
        batch.revision().value()), receipt, at).replaceWith(batch);
  }
}
