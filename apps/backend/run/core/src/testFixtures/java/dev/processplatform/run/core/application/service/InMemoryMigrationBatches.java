package dev.processplatform.run.core.application.service;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import io.smallrye.mutiny.Uni;

public class InMemoryMigrationBatches implements MigrationBatches {

  private final InMemoryMigrationReceipts receipts;
  private final Map<MigrationBatchId, MigrationBatch> batches = new ConcurrentHashMap<>();

  public InMemoryMigrationBatches() {
    this(new InMemoryMigrationReceipts());
  }

  public InMemoryMigrationBatches(InMemoryMigrationReceipts receipts) {
    this.receipts = receipts;
  }

  public InMemoryMigrationReceipts receipts() {
    return receipts;
  }

  @Override
  public Uni<Optional<MigrationBatch>> find(WorkspaceId workspace,
      MigrationBatchId id) {
    return Uni.createFrom().item(Optional.ofNullable(batches.get(id)));
  }

  @Override
  public Uni<MigrationBatch> save(WorkspaceId workspace, MigrationBatch batch) {
    batches.put(batch.id(), batch);
    return Uni.createFrom().item(batch);
  }

  @Override
  public Uni<MigrationBatch> save(WorkspaceId workspace, MigrationBatch batch,
      NewReceipt receipt, Instant at) {
    return receipts.record(receipt, at)
        .flatMap(ignored -> save(workspace, batch));
  }

  public void clear() {
    batches.clear();
    receipts.clear();
  }
}
