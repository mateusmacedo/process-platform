package dev.playground.task.consumer.adapters.in.queue;

import dev.playground.task.core.application.service.CloseRunTasks;
import dev.playground.task.core.application.service.SupersedeMigratedTasks;
import java.util.Objects;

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
