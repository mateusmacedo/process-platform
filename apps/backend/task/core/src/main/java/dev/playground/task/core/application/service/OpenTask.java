package dev.playground.task.core.application.service;

import dev.playground.task.core.domain.model.Authorship;
import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.TaskDispatch;
import dev.playground.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

/**
 * Abre a tarefa que a execução pediu ({@code task.dispatched.v1}).
 *
 * <p>
 * NOTE: o id da tarefa é o da ativação ({@code <runId>.<activationId>}), então
 * a mesma mensagem entregue de novo, ou duas entregas ao mesmo tempo, acham a
 * tarefa já aberta e não criam outra. A chave do contexto é o {@code eventId}
 * da mensagem, e o autor é o sistema.
 */
public final class OpenTask {

  public record Command(TaskDispatch dispatch, CommandContext context) {

    public Command {
      Objects.requireNonNull(dispatch, "dispatch");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Tasks tasks;
  private final Clock clock;

  public OpenTask(Tasks tasks, Clock clock) {
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<HumanTask> execute(Command command) {
    Objects.requireNonNull(command, "command");
    TaskDispatch dispatch = command.dispatch();
    return tasks.find(dispatch.workspace(), dispatch.task())
        .flatMap(found -> foundOrOpened(found, command));
  }

  private Uni<HumanTask> foundOrOpened(HumanTask found, Command command) {
    if (found != null) {
      return Uni.createFrom().item(found);
    }
    TaskDispatch dispatch = command.dispatch();
    CommandContext context = command.context();
    Authorship by = new Authorship(dispatch.workspace(), context.actor(),
        context.key(), clock.instant());
    return tasks
        .create(dispatch.workspace(), HumanTask.open(dispatch, by), context)
        .onFailure(TaskWrites::isConflict).recoverWithUni(() -> TaskLookup
            .require(tasks, dispatch.workspace(), dispatch.task()));
  }
}
