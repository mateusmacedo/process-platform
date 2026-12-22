package dev.processplatform.run.core.domain.port.out;

import java.util.List;

import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationBatch;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As gravações de pedido de migração que levam comandos ao worker: o cabeçalho
 * e o comando da análise, e o lote, os registros dos itens e os primeiros
 * comandos. Cada uma é uma só transação, com a outbox (ADR 0040).
 */
public interface MigrationRequests {

  Uni<Void> startAnalysis(WorkspaceId workspace, MigrationAnalysis analysis,
      CommandContext context);

  Uni<Void> startBatch(WorkspaceId workspace, MigrationBatch batch,
      List<MigrationRecord> records, List<RunId> sending,
      CommandContext context);

  /**
   * Enfileira itens de um lote já criado: os registros novos, que só entram se
   * a chave não existir, e os comandos de migração deles. Não regrava o
   * cabeçalho do lote. Falha com conflito se outro avanço já criou um desses
   * itens.
   */
  Uni<Void> enqueueBatchItems(WorkspaceId workspace,
      List<MigrationRecord> records, List<RunId> sending,
      CommandContext context);
}
