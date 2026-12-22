package dev.processplatform.run.core.application.service;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Lê a execução do workspace do pedido. A de outro workspace responde como
 * inexistente, sem revelar que existe (ADR 0033).
 */
final class RunLookup {

  private RunLookup() {
  }

  static Uni<ProcessRun> require(Runs runs, WorkspaceId workspace, RunId id) {
    return runs.find(workspace, id).onItem().ifNull()
        .failWith(() -> RunError.notFound("Execução não encontrada"));
  }
}
