package dev.processplatform.run.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As análises dos planos de migração do workspace. A gravação confere a
 * revisão.
 */
public interface MigrationAnalyses {

  Uni<Optional<MigrationAnalysis>> find(WorkspaceId workspace,
      MigrationAnalysisId id);

  Uni<MigrationAnalysis> save(WorkspaceId workspace,
      MigrationAnalysis analysis);
}
