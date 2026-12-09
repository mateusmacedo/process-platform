package dev.playground.process.core.application.service;

import dev.playground.process.core.ProcessError;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.ProcessSummary;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.Definitions;
import io.smallrye.mutiny.Uni;

/**
 * Lê a definição do workspace ou recusa com {@code not_found}: o processo de
 * outro workspace não existe para quem pede (ADR 0033).
 */
final class ProcessLookup {

  private static final String MISSING = "Processo não encontrado.";

  private ProcessLookup() {
  }

  static Uni<ProcessSummary> require(Definitions definitions,
      WorkspaceId workspace, ProcessId id) {
    return definitions.find(workspace, id).onItem().ifNull()
        .failWith(() -> ProcessError.notFound(MISSING));
  }
}
