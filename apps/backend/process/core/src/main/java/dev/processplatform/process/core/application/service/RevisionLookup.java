package dev.processplatform.process.core.application.service;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import io.smallrye.mutiny.Uni;

/** Lê a revisão do rascunho ou recusa com {@code not_found}. */
final class RevisionLookup {

  private static final String MISSING = "Revisão não encontrada.";

  private RevisionLookup() {
  }

  static Uni<DraftRevision> require(Definitions definitions,
      WorkspaceId workspace, ProcessId process, long number) {
    return definitions.revision(workspace, process, number).onItem().ifNull()
        .failWith(() -> ProcessError.notFound(MISSING));
  }
}
