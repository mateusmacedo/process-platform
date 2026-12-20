package dev.playground.run.core.domain.port.out;

import dev.playground.run.core.domain.model.MigrationPlan;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunMigrationAnalyzer;
import dev.playground.run.core.domain.model.RunMigrationVerdict;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A análise da execução contra o plano, feita de novo sobre o estado atual.
 * A fase diz se a execução pode estar ativa (prévia) ou já está pausada.
 */
public interface MigrationReanalysis {

  Uni<RunMigrationVerdict> reanalyze(WorkspaceId workspace, MigrationPlan plan,
      ProcessRun run, RunMigrationAnalyzer.Phase phase);
}
