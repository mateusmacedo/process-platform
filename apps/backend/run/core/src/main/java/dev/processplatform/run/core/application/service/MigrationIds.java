package dev.processplatform.run.core.application.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationBatchId;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/**
 * Os ids dos pedidos que têm chave de idempotência: a mesma chave no mesmo
 * plano dá o mesmo id, então a repetição acha o que a primeira gravou.
 */
final class MigrationIds {

  private MigrationIds() {
  }

  static MigrationAnalysisId analysis(WorkspaceId workspace,
      MigrationPlanId plan, IdempotencyKey key) {
    return new MigrationAnalysisId(name("analysis", workspace.value(),
        plan.value(), key.value()));
  }

  static MigrationBatchId batch(WorkspaceId workspace, MigrationPlanId plan,
      IdempotencyKey key) {
    return new MigrationBatchId(name("batch", workspace.value(), plan.value(),
        key.value()));
  }

  /** A execução nova de uma migração: a mesma para a mesma execução no lote. */
  static RunId newRun(MigrationBatchId batch, RunId run) {
    return new RunId(name("run", batch.value(), run.value()));
  }

  private static String name(String... parts) {
    return UUID.nameUUIDFromBytes(String.join("|", parts)
        .getBytes(StandardCharsets.UTF_8)).toString();
  }
}
