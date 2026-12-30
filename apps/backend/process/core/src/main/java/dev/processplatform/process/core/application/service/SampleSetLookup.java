package dev.processplatform.process.core.application.service;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import io.smallrye.mutiny.Uni;

/**
 * Lê o conjunto do processo ou recusa com {@code not_found}: o de outro
 * processo não existe para quem pede.
 */
final class SampleSetLookup {

  private static final String MISSING = "Conjunto de exemplo não encontrado.";

  private SampleSetLookup() {
  }

  static Uni<StoredSampleSet> require(SampleSets sets, WorkspaceId workspace,
      ProcessId process, SampleSetId id) {
    return sets.find(workspace, process, id).onItem().ifNull()
        .failWith(() -> ProcessError.notFound(MISSING));
  }
}
