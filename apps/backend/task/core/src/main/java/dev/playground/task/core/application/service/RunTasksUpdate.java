package dev.playground.task.core.application.service;

import dev.playground.task.core.domain.model.Authorship;
import dev.playground.task.core.domain.model.Change;
import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.WorkspaceId;
import dev.playground.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;

/**
 * O caminho comum das mensagens que mudam todas as tarefas de uma execução:
 * aplica a mudança a cada tarefa, uma depois da outra, cada uma na sua
 * gravação e com nova tentativa quando a tarefa mudou desde a leitura.
 */
final class RunTasksUpdate {

  private final Tasks tasks;
  private final Clock clock;

  RunTasksUpdate(Tasks tasks, Clock clock) {
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<List<HumanTask>> apply(WorkspaceId workspace, RunId run,
      CommandContext context,
      BiFunction<HumanTask, Authorship, Change<HumanTask>> change) {
    return tasks.ofRun(workspace, run)
        .onItem().transformToMulti(found -> Multi.createFrom().iterable(found))
        .onItem().transformToUniAndConcatenate(
            task -> updated(workspace, task, context, change))
        .collect().asList();
  }

  private Uni<HumanTask> updated(WorkspaceId workspace, HumanTask task,
      CommandContext context,
      BiFunction<HumanTask, Authorship, Change<HumanTask>> change) {
    return TaskWrites.retrying(() -> TaskLookup
        .require(tasks, workspace, task.id()).flatMap(current -> {
          Authorship by = new Authorship(workspace, context.actor(),
              context.key(), clock.instant());
          return TaskWrites.save(tasks, workspace, change.apply(current, by),
              context);
        }));
  }
}
