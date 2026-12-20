package dev.playground.run.core.domain.port.out;

import dev.playground.run.core.domain.model.MigrationBatch;
import dev.playground.run.core.domain.model.MigrationBatchId;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.Optional;

/** Os lotes de migração do workspace. */
public interface MigrationBatches {

  Uni<Optional<MigrationBatch>> find(WorkspaceId workspace,
      MigrationBatchId id);

  Uni<MigrationBatch> save(WorkspaceId workspace, MigrationBatch batch);
}
