package dev.playground.run.core.application.service;

import java.util.Objects;

import dev.playground.run.core.RunError;
import dev.playground.run.core.domain.model.MigrationBatchId;
import dev.playground.run.core.domain.model.RunPermission;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.Grants;
import dev.playground.run.core.domain.port.out.MigrationBatches;
import dev.playground.run.core.domain.port.out.MigrationRecords;
import io.smallrye.mutiny.Uni;

/**
 * Lê o lote com o estado de cada item e o relatório, com
 * {@code executions:migrate}.
 */
public final class GetMigrationBatch {

  private final Grants grants;
  private final MigrationBatches batches;
  private final MigrationRecords records;

  public GetMigrationBatch(Grants grants, MigrationBatches batches,
      MigrationRecords records) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.batches = Objects.requireNonNull(batches, "batches");
    this.records = Objects.requireNonNull(records, "records");
  }

  public Uni<MigrationBatchView> execute(WorkspaceId workspace,
      MigrationBatchId id) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> batches.find(workspace, id).flatMap(found -> {
          if (found.isEmpty()) {
            return Uni.createFrom().failure(RunError.notFound(
                "O lote de migração não foi encontrado."));
          }
          return BatchViews.of(workspace, found.get(), records);
        }));
  }
}
