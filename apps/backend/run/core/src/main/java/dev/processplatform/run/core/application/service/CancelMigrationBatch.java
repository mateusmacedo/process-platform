package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.run.core.domain.port.out.MigrationReceipts;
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
  private final MigrationReceipts receipts;
  private final Clock clock;

  public CancelMigrationBatch(Grants grants, MigrationBatches batches,
      MigrationRecords records, MigrationReceipts receipts, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.batches = Objects.requireNonNull(batches, "batches");
    this.records = Objects.requireNonNull(records, "records");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<MigrationBatchView> execute(WorkspaceId workspace,
      MigrationBatchId id, MigrationKey key) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> {
          ReceiptScope scope = key.scopeOf(workspace, actor);
          return KeyedMigration.run(receipts, scope, key,
              found -> replay(workspace, scope, key, found),
              () -> cancelled(workspace, id, scope, key)
                  .flatMap(batch -> finish(workspace, batch, scope, key)));
        });
  }

  // WHY: o cancelamento grava o cabeçalho e depois cada item. O recibo nasce com
  // o cabeçalho e recebe a resposta no fim; a repetição que o encontra sem ela
  // termina o que ficou, porque encerrar os itens pendentes converge.
  private Uni<MigrationBatchView> replay(WorkspaceId workspace,
      ReceiptScope scope, MigrationKey key, Receipt found) {
    if (found.result() instanceof MigrationBatchView view) {
      return Uni.createFrom().item(view);
    }
    return finish(workspace, found.result(MigrationBatch.class), scope, key);
  }

  private Uni<MigrationBatch> cancelled(WorkspaceId workspace,
      MigrationBatchId id, ReceiptScope scope, MigrationKey key) {
    return batches.find(workspace, id).flatMap(found -> {
      if (found.isEmpty()) {
        return Uni.createFrom().failure(
            RunError.notFound("O lote de migração não foi encontrado."));
      }
      MigrationBatch batch = found.get();
      MigrationBatch cancelled = batch.cancel(batch.revision());
      NewReceipt receipt = new NewReceipt(scope, key.requestHash(), cancelled);
      if (cancelled == batch) {
        return receipts.record(receipt, clock.instant()).replaceWith(batch);
      }
      return batches.save(workspace, cancelled, receipt, clock.instant());
    });
  }

  private Uni<MigrationBatchView> finish(WorkspaceId workspace,
      MigrationBatch batch, ReceiptScope scope, MigrationKey key) {
    return abortNotStarted(workspace, batch)
        .flatMap(ignored -> BatchViews.of(workspace, batch, records))
        .call(view -> receipts.complete(
            new NewReceipt(scope, key.requestHash(), view), clock.instant()));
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
