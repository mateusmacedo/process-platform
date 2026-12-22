package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationNodeMap;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.ProcessGraphs;
import io.smallrye.mutiny.Uni;

/**
 * Troca o mapa de nós do plano se a revisão lida ainda for a atual; a troca
 * sobe a revisão, e a análise que foi feita antes fica desatualizada.
 */
public final class UpdateMigrationPlan {

  private final Grants grants;
  private final MigrationPlans plans;
  private final ProcessGraphs graphs;
  private final Clock clock;

  public UpdateMigrationPlan(Grants grants, MigrationPlans plans,
      ProcessGraphs graphs, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.plans = Objects.requireNonNull(plans, "plans");
    this.graphs = Objects.requireNonNull(graphs, "graphs");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<MigrationPlan> execute(WorkspaceId workspace, MigrationPlanId id,
      Revision expected, Map<String, String> nodeMap) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> plans.find(workspace, id).flatMap(found -> {
          if (found.isEmpty()) {
            return Uni.createFrom().failure(RunError.notFound(
                "O plano de migração não foi encontrado."));
          }
          MigrationPlan current = found.get();
          return graphs.find(workspace, current.from()).flatMap(
              from -> graphs.find(workspace, current.to()).flatMap(to -> {
                if (from.isEmpty() || to.isEmpty()) {
                  return Uni.createFrom().failure(
                      RunError.notFound("A versão do plano não existe mais."));
                }
                Map<String, String> checked = MigrationNodeMap.checked(
                    nodeMap, from.get(), to.get());
                return plans.save(workspace, current.withNodeMap(checked,
                    expected, actor, clock.instant()));
              }));
        }));
  }
}
