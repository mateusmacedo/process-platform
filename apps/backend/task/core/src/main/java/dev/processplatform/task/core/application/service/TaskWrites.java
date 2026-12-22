package dev.processplatform.task.core.application.service;

import java.util.function.Supplier;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * A gravação da tarefa que pessoas e mensagens da execução disputam.
 *
 * <p>
 * NOTE: a gravação recusada porque a tarefa mudou desde a leitura
 * ({@code conflict}) faz o comando ler de novo e tentar outra vez, até
 * {@link #ATTEMPTS} vezes; depois disso, o {@code conflict} chega a quem
 * chamou. Assim, de duas pessoas decidindo ao mesmo tempo, a que grava depois
 * relê a tarefa já decidida e recebe {@code task_closed}.
 */
final class TaskWrites {

  static final int ATTEMPTS = 3;

  private TaskWrites() {
  }

  static <T> Uni<T> retrying(Supplier<Uni<? extends T>> attempt) {
    return Uni.createFrom().deferred(attempt)
        .onFailure(TaskWrites::isConflict).retry().atMost(ATTEMPTS - 1L);
  }

  /** Grava a mudança; sem fatos, devolve a tarefa como está. */
  static Uni<HumanTask> save(Tasks tasks, WorkspaceId workspace,
      Change<HumanTask> change, CommandContext context) {
    if (change.isEmpty()) {
      return Uni.createFrom().item(change.state());
    }
    return tasks.save(workspace, change, context);
  }

  static boolean isConflict(Throwable failure) {
    return failure instanceof TaskError error
        && error.code() == TaskError.Code.CONFLICT;
  }
}
