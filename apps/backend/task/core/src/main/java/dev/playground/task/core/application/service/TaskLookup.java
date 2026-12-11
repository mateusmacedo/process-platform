package dev.playground.task.core.application.service;

import dev.playground.task.core.TaskError;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Lê a tarefa do workspace do pedido. A de outro workspace responde como
 * inexistente, sem revelar que existe (ADR 0033).
 */
final class TaskLookup {

  private TaskLookup() {
  }

  static Uni<HumanTask> require(Tasks tasks, WorkspaceId workspace,
      TaskId id) {
    return tasks.find(workspace, id).onItem().ifNull()
        .failWith(() -> TaskError.notFound("Tarefa não encontrada"));
  }
}
