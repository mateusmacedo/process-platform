package dev.processplatform.task.core.application.service;

import java.util.Objects;

import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;

/** A tarefa que o pedido da API aponta, pelo workspace da rota. */
public record TaskTarget(WorkspaceId workspace, TaskId task) {

  public TaskTarget {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(task, "task");
  }
}
