package dev.processplatform.run.core.domain.port.out;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Os lotes de migração do workspace. */
public interface MigrationBatches {

  Uni<Optional<MigrationBatch>> find(WorkspaceId workspace,
      MigrationBatchId id);

  Uni<MigrationBatch> save(WorkspaceId workspace, MigrationBatch batch);

  /** Grava e deixa o recibo do pedido na mesma transação. */
  Uni<MigrationBatch> save(WorkspaceId workspace, MigrationBatch batch,
      NewReceipt receipt, Instant at);
}
