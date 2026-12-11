package dev.playground.task.core.application.service;

import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WorkspaceId;
import java.util.Objects;

/** A tarefa que o pedido da API aponta, pelo workspace da rota. */
public record TaskTarget(WorkspaceId workspace, TaskId task) {

  public TaskTarget {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(task, "task");
  }
}
