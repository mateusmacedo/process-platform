package dev.processplatform.task.consumer.adapters.in.queue;

import java.util.Objects;

import dev.processplatform.task.core.application.service.CloseRunTasks;
import dev.processplatform.task.core.application.service.SupersedeMigratedTasks;

/**
 * Os casos de uso que encerram as tarefas de uma execução: o fechamento dela
 * ({@code run.closed.v1}) e a migração para outra execução
 * ({@code run.migrated.v1}).
 */
public record RunEndings(CloseRunTasks close, SupersedeMigratedTasks migrated) {

  public RunEndings {
    Objects.requireNonNull(close, "close");
    Objects.requireNonNull(migrated, "migrated");
  }
}
