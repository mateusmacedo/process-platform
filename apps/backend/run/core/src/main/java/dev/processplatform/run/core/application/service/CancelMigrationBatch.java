package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.MigrationStage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Cancela o lote e encerra os itens que ainda não começaram: o cabeçalho sai
 * com {@code cancelled}, e cada registro em {@code REQUESTED} vai para
 * {@code ABORTED} com o motivo do cancelamento. Os itens em curso seguem.
 */
public final class CancelMigrationBatch {

  private final Grants grants;
  private final MigrationBatches batches;
  private final MigrationRecords records;
  private final Clock clock;

  public CancelMigrationBatch(Grants grants, MigrationBatches batches,
      MigrationRecords records, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.batches = Objects.requireNonNull(batches, "batches");
    this.records = Objects.requireNonNull(records, "records");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<MigrationBatchView> execute(WorkspaceId workspace,
      MigrationBatchId id) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> batches.find(workspace, id).flatMap(found -> {
          if (found.isEmpty()) {
            return Uni.createFrom().failure(RunError.notFound(
                "O lote de migração não foi encontrado."));
          }
          MigrationBatch batch = found.get();
          MigrationBatch cancelled = batch.cancel(batch.revision());
          Uni<MigrationBatch> saved = cancelled == batch
              ? Uni.createFrom().item(batch)
              : batches.save(workspace, cancelled);
          return saved.flatMap(current -> abortNotStarted(workspace, current)
              .flatMap(ignored -> BatchViews.of(workspace, current, records)));
        }));
  }

  private Uni<Void> abortNotStarted(WorkspaceId workspace,
      MigrationBatch batch) {
    return Multi.createFrom().iterable(batch.runs())
        .onItem().transformToUniAndConcatenate(run -> abortIfRequested(
            workspace, batch, run))
        .collect().asList()
        .replaceWithVoid();
  }

  private Uni<Void> abortIfRequested(WorkspaceId workspace,
      MigrationBatch batch,
      RunId run) {
    return records.find(workspace, batch.plan(), run).flatMap(found -> {
      if (found.isEmpty() || found.get().stage() != MigrationStage.REQUESTED) {
        return Uni.createFrom().voidItem();
      }
      MigrationRecord aborted = found.get().end(MigrationStage.ABORTED,
          MigrationBatch.CANCELLED_REASON, clock.instant());
      return records.save(workspace, aborted).replaceWithVoid();
    });
  }
}
