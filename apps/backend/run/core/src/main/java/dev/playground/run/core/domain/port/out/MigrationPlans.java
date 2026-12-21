package dev.playground.run.core.domain.port.out;

import java.util.Optional;

import dev.playground.run.core.domain.model.MigrationPlan;
import dev.playground.run.core.domain.model.MigrationPlanId;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Os planos de migração do workspace. A gravação confere a revisão. */
public interface MigrationPlans {

  Uni<Optional<MigrationPlan>> find(WorkspaceId workspace, MigrationPlanId id);

  Uni<MigrationPlan> save(WorkspaceId workspace, MigrationPlan plan);
}
