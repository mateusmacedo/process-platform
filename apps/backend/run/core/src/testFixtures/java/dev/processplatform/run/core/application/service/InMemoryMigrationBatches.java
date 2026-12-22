package dev.processplatform.run.core.application.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import io.smallrye.mutiny.Uni;

public class InMemoryMigrationBatches implements MigrationBatches {

  private final Map<MigrationBatchId, MigrationBatch> batches = new ConcurrentHashMap<>();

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

  public void clear() {
    batches.clear();
  }
}
