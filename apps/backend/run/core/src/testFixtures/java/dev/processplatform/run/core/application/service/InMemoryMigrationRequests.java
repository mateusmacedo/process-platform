package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationRequests;
import io.smallrye.mutiny.Uni;

/**
 * Grava nos fakes das portas de leitura, e guarda o que foi mandado à outbox
 * em cada pedido, para o teste conferir o que sai junto do cabeçalho.
 */
public class InMemoryMigrationRequests implements MigrationRequests {

  private final InMemoryMigrationAnalyses analyses;
  private final InMemoryMigrationBatches batches;
  private final InMemoryMigrationRecords records;
  private final List<RunId> sent = new ArrayList<>();

  public InMemoryMigrationRequests(InMemoryMigrationAnalyses analyses,
      InMemoryMigrationBatches batches, InMemoryMigrationRecords records) {
    this.analyses = analyses;
    this.batches = batches;
    this.records = records;
  }

  public List<RunId> sent() {
    return List.copyOf(sent);
  }

  @Override
  public Uni<Void> startAnalysis(WorkspaceId workspace,
      MigrationAnalysis analysis,
      CommandContext context) {
    return analyses.save(workspace, analysis).replaceWithVoid();
  }

  @Override
  public Uni<Void> startBatch(WorkspaceId workspace, MigrationBatch batch,
      List<MigrationRecord> rows, List<RunId> sending, CommandContext context) {
    sent.addAll(sending);
    return batches.save(workspace, batch)
        .chain(() -> saveAll(workspace, rows));
  }

  @Override
  public Uni<Void> enqueueBatchItems(WorkspaceId workspace,
      List<MigrationRecord> rows, List<RunId> sending, CommandContext context) {
    return Uni.createFrom().voidItem()
        .chain(() -> requireAbsent(workspace, rows, 0))
        .chain(() -> {
          sent.addAll(sending);
          return saveAll(workspace, rows);
        });
  }

  private Uni<Void> requireAbsent(WorkspaceId workspace,
      List<MigrationRecord> rows, int index) {
    if (index == rows.size()) {
      return Uni.createFrom().voidItem();
    }
    MigrationRecord row = rows.get(index);
    return records.find(workspace, row.plan(), row.run()).chain(found -> {
      if (found.isPresent()) {
        return Uni.createFrom().failure(RunError.conflict(
            "O pedido de migração mudou ou já existe. Recarregue e tente de novo."));
      }
      return requireAbsent(workspace, rows, index + 1);
    });
  }

  private Uni<Void> saveAll(WorkspaceId workspace, List<MigrationRecord> rows) {
    Uni<Void> chain = Uni.createFrom().voidItem();
    for (MigrationRecord row : rows) {
      chain = chain.chain(() -> records.save(workspace, row).replaceWithVoid());
    }
    return chain;
  }

  public void clear() {
    sent.clear();
  }
}
