package dev.processplatform.run.core.domain.port.out;

import java.util.List;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.MigrationRecord;
import dev.processplatform.run.core.domain.model.OpenMigration;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os registros de migração, por plano e execução. A gravação confere a
 * revisão, e um registro só é criado uma vez por par.
 */
public interface MigrationRecords {

  Uni<Optional<MigrationRecord>> find(WorkspaceId workspace,
      MigrationPlanId plan, RunId run);

  Uni<List<MigrationRecord>> listUnfinished(WorkspaceId workspace,
      MigrationPlanId plan);

  Uni<MigrationRecord> save(WorkspaceId workspace,
      MigrationRecord migrationRecord);

  /**
   * Os registros ainda não terminados de todos os planos, para o reconciliador.
   */
  Uni<List<OpenMigration>> listOpen();
}
