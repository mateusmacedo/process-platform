package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import io.smallrye.mutiny.Uni;

/** Lê o plano de migração do workspace, com {@code executions:migrate}. */
public final class GetMigrationPlan {

  private final Grants grants;
  private final MigrationPlans plans;

  public GetMigrationPlan(Grants grants, MigrationPlans plans) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.plans = Objects.requireNonNull(plans, "plans");
  }

  public Uni<MigrationPlan> execute(WorkspaceId workspace, MigrationPlanId id) {
    return MigrationAccess.actorWith(grants, workspace, RunPermission.MIGRATE)
        .flatMap(actor -> plans.find(workspace, id).map(found -> found
            .orElseThrow(() -> RunError.notFound(
                "O plano de migração não foi encontrado."))));
  }
}
