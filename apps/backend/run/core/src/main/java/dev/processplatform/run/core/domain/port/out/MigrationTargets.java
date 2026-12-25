package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O destino de um plano de migração, lido da versão publicada de destino. A
 * {@code correlationId} é a da operação que o pede.
 */
public interface MigrationTargets {

  Uni<MigrationTarget> resolve(WorkspaceId workspace, MigrationPlan plan,
      String correlationId);
}
