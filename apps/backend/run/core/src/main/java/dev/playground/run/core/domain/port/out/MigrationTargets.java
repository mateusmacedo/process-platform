package dev.playground.run.core.domain.port.out;

import dev.playground.run.core.domain.model.MigrationPlan;
import dev.playground.run.core.domain.model.MigrationTarget;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** O destino de um plano de migração, lido da versão publicada de destino. */
public interface MigrationTargets {

  Uni<MigrationTarget> resolve(WorkspaceId workspace, MigrationPlan plan);
}
