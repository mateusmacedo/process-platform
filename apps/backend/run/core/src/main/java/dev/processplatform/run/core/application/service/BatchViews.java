package dev.processplatform.run.core.application.service;

import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/** Lê o estado de cada item do lote no registro de cada execução. */
final class BatchViews {

  private BatchViews() {
  }

  static Uni<MigrationBatchView> of(WorkspaceId workspace, MigrationBatch batch,
      MigrationRecords records) {
    return Multi.createFrom().iterable(batch.runs())
        .onItem().transformToUniAndConcatenate(run -> item(workspace, batch,
            run, records))
        .collect().asList()
        .map(items -> MigrationBatchView.of(batch, items));
  }

  private static Uni<MigrationBatchView.Item> item(WorkspaceId workspace,
      MigrationBatch batch, RunId run, MigrationRecords records) {
    return records.find(workspace, batch.plan(), run).map(found -> {
      Optional<MigrationRecord> migrationRecord = found;
      return new MigrationBatchView.Item(run, batch.statusOf(migrationRecord),
          migrationRecord.flatMap(MigrationRecord::reason),
          migrationRecord.map(MigrationRecord::newRun));
    });
  }
}
