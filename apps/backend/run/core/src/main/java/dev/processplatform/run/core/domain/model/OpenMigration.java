package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * Um registro de migração ainda não terminado, com o workspace que o guarda.
 */
public record OpenMigration(WorkspaceId workspace,
    MigrationRecord migrationRecord) {

  public OpenMigration {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(migrationRecord, "migrationRecord");
  }
}
