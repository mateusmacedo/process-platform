package dev.processplatform.task.core.application.service;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Lê a tarefa do workspace do pedido. A de outro workspace responde como
 * inexistente, sem revelar que existe (ADR 0033), e a que quem pede não vê
 * também.
 */
final class TaskLookup {

  private TaskLookup() {
  }

  static Uni<HumanTask> require(Tasks tasks, WorkspaceId workspace,
      TaskId id) {
    return tasks.find(workspace, id).onItem().ifNull()
        .failWith(TaskLookup::missing);
  }

  /** A resposta à tarefa que não existe ou que quem pede não vê. */
  static TaskError missing() {
    return TaskError.notFound("Tarefa não encontrada");
  }
}
