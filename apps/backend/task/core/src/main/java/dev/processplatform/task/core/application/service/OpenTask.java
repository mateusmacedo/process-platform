package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Abre a tarefa que a execução pediu ({@code task.dispatched.v1}), no estado
 * que a pausa ou o encerramento já recebidos da execução dariam a ela.
 *
 * <p>
 * NOTE: o id da tarefa é o da ativação ({@code <runId>.<activationId>}), então
 * a mesma mensagem entregue de novo, ou duas entregas ao mesmo tempo, acham a
 * tarefa já aberta e não criam outra. A chave do contexto é o {@code eventId}
 * da mensagem, e o autor é o sistema. A criação recusada ({@code conflict}),
 * porque outra entrega abriu a tarefa ou o controle da execução mudou desde a
 * leitura, faz a abertura ler as duas de novo.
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
    return TaskWrites
        .retrying(tasks,
            WriteSubject.ofTask(dispatch.workspace(), dispatch.task(),
                command.context()),
            () -> tasks.find(dispatch.workspace(), dispatch.task())
                .flatMap(found -> foundOrOpened(found, command)));
  }

  private Uni<HumanTask> foundOrOpened(HumanTask found, Command command) {
    if (found != null) {
      return Uni.createFrom().item(found);
    }
    TaskDispatch dispatch = command.dispatch();
    return tasks.runStatus(dispatch.workspace(), dispatch.run())
        .flatMap(status -> opened(status, command));
  }

  private Uni<HumanTask> opened(RunStatus status, Command command) {
    TaskDispatch dispatch = command.dispatch();
    CommandContext context = command.context();
    return predecessorOf(status, dispatch)
        .flatMap(predecessor -> tasks.create(dispatch.workspace(),
            HumanTask.open(dispatch, status, Optional.ofNullable(predecessor),
                authorship(command)),
            dispatch.data(), status, context));
  }

  /** WHY: a execução antiga da migração é lida pela mesma ativação. */
  private Uni<HumanTask> predecessorOf(RunStatus status,
      TaskDispatch dispatch) {
    if (status.predecessor().isEmpty()) {
      return Uni.createFrom().nullItem();
    }
    return tasks.find(dispatch.workspace(),
        TaskId.of(status.predecessor().get(), dispatch.activation()));
  }

  private Authorship authorship(Command command) {
    TaskDispatch dispatch = command.dispatch();
    CommandContext context = command.context();
    return new Authorship(dispatch.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
