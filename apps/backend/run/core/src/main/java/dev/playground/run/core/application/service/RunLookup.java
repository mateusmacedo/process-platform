package dev.playground.run.core.application.service;

import dev.playground.run.core.RunError;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.Runs;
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
