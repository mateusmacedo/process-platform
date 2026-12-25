package dev.processplatform.task.core.application.service;

import java.util.Objects;

import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteSubject;

/** A tarefa que o pedido da API aponta, pelo workspace da rota. */
public record TaskTarget(WorkspaceId workspace, TaskId task) {

  public TaskTarget {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(task, "task");
  }

  /** A gravação do pedido, para contar a disputa dela. */
  WriteSubject subject(CommandContext context) {
    return WriteSubject.ofTask(workspace, task, context);
  }
}
