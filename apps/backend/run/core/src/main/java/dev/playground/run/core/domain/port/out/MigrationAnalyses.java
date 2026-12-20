package dev.playground.run.core.domain.port.out;

import dev.playground.run.core.domain.model.MigrationAnalysis;
import dev.playground.run.core.domain.model.MigrationAnalysisId;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.Optional;

/** As análises dos planos de migração do workspace. A gravação confere a revisão. */
public interface MigrationAnalyses {

  Uni<Optional<MigrationAnalysis>> find(WorkspaceId workspace,
      MigrationAnalysisId id);

  Uni<MigrationAnalysis> save(WorkspaceId workspace,
      MigrationAnalysis analysis);
}
