package dev.processplatform.task.core.domain.model;

import java.util.Optional;

/** Permissões do catálogo do {@code access} que valem para tarefas. */
public enum TaskPermission {
  READ("tasks:read"),
  COMPLETE("tasks:complete"),
  ASSIGN("tasks:assign"),
  /** Só para baixar o arquivo de uma decisão. */
  EXECUTIONS_READ("executions:read");

  private final String value;

  TaskPermission(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }

  /** A permissão de tarefas com esse nome; vazia para as de outros. */
  public static Optional<TaskPermission> of(String value) {
    for (TaskPermission permission : values()) {
      if (permission.value.equals(value)) {
        return Optional.of(permission);
      }
    }
    return Optional.empty();
  }
}
