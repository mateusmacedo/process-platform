package dev.processplatform.run.core.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.model.ResumeEntry;

/** O veredito da análise de uma execução: migra, ou os motivos que impedem. */
public sealed interface RunMigrationVerdict {

  /**
   * A entrada de retomada da execução nova, os avisos do que não foi levado
   * e as tarefas abertas que a migração reemite (P43).
   */
  record Migratable(ResumeEntry entry, List<String> warnings,
      List<TaskId> affectedTasks) implements RunMigrationVerdict {

    public Migratable {
      warnings = List.copyOf(warnings);
      affectedTasks = List.copyOf(affectedTasks);
    }
  }

  record NotMigratable(List<MigrationBlock> blocks)
      implements
        RunMigrationVerdict {

    public NotMigratable {
      blocks = List.copyOf(blocks);
    }
  }
}
