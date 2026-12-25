package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunMigrationAnalyzer;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A análise da execução contra o plano, feita de novo sobre o estado atual.
 * A fase diz se a execução pode estar ativa (prévia) ou já está pausada, e a
 * {@code correlationId} é a da operação que pede a análise.
 */
public interface MigrationReanalysis {

  Uni<RunMigrationVerdict> reanalyze(WorkspaceId workspace, MigrationPlan plan,
      ProcessRun run, RunMigrationAnalyzer.Phase phase, String correlationId);
}
