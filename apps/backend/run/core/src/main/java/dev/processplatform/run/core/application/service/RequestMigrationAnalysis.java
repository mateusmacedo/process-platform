package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.MigrationAnalyses;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.MigrationRequests;
import io.smallrye.mutiny.Uni;

/**
 * Pede a análise do plano: grava o cabeçalho em {@code RUNNING} e o comando
 * {@code run.analysis-requested.v1} na mesma transação. O cálculo é do worker.
 * A mesma chave no mesmo plano devolve a análise que a primeira gravou: o id
 * sai do plano e da chave, então a repetição acha o mesmo cabeçalho.
 */
public final class RequestMigrationAnalysis {

  private final Grants grants;
  private final MigrationPlans plans;
  private final MigrationAnalyses analyses;
  private final MigrationRequests requests;
  private final Clock clock;

  public RequestMigrationAnalysis(Grants grants, MigrationPlans plans,
      MigrationAnalyses analyses, MigrationRequests requests, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.plans = Objects.requireNonNull(plans, "plans");
    this.analyses = Objects.requireNonNull(analyses, "analyses");
    this.requests = Objects.requireNonNull(requests, "requests");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<MigrationAnalysis> execute(WorkspaceId workspace,
      MigrationPlanId planId, CommandRequest command) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> plans.find(workspace, planId).flatMap(found -> {
          if (found.isEmpty()) {
            return Uni.createFrom().failure(RunError.notFound(
                "O plano de migração não foi encontrado."));
          }
          MigrationPlan plan = found.get();
          var analysisId = MigrationIds.analysis(workspace, planId,
              command.key());
          return analyses.find(workspace, analysisId).flatMap(existing -> {
            if (existing.isPresent()) {
              return Uni.createFrom().item(existing.get());
            }
            MigrationAnalysis started = MigrationAnalysis.start(analysisId,
                plan.id(), clock.instant());
            return requests.startAnalysis(workspace, started,
                command.by(actor)).replaceWith(started);
          });
        }));
  }
}
