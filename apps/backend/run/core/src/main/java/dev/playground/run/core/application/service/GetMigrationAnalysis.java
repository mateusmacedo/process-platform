package dev.playground.run.core.application.service;

import java.util.Objects;

import dev.playground.run.core.RunError;
import dev.playground.run.core.domain.model.MigrationAnalysis;
import dev.playground.run.core.domain.model.MigrationAnalysisId;
import dev.playground.run.core.domain.model.MigrationPlanId;
import dev.playground.run.core.domain.model.RunPermission;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.Grants;
import dev.playground.run.core.domain.port.out.MigrationAnalyses;
import io.smallrye.mutiny.Uni;

/** Lê a análise de um plano, com o relatório por execução. */
public final class GetMigrationAnalysis {

  private final Grants grants;
  private final MigrationAnalyses analyses;

  public GetMigrationAnalysis(Grants grants, MigrationAnalyses analyses) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.analyses = Objects.requireNonNull(analyses, "analyses");
  }

  public Uni<MigrationAnalysis> execute(WorkspaceId workspace,
      MigrationPlanId plan, MigrationAnalysisId id) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> analyses.find(workspace, id).map(found -> found
            .filter(analysis -> analysis.plan().equals(plan))
            .orElseThrow(() -> RunError.notFound(
                "A análise não foi encontrada neste plano."))));
  }
}
