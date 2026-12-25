package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WithdrawalReason;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Supera a tarefa cuja etapa fechou sem a decisão da pessoa
 * ({@code task.withdrawn.v1}): por uma exceção interruptiva ou um prazo, ou
 * pelo fim do caminho. A tarefa já final, ou de outra execução, fica como
 * está; a que ainda não existe falha, e a mensagem volta pela fila.
 */
public final class WithdrawTask {

  public record Command(WorkspaceId workspace, TaskId task, RunId run,
      ActivationId activation, WithdrawalReason reason,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(activation, "activation");
      Objects.requireNonNull(reason, "reason");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Tasks tasks;
  private final Clock clock;

  public WithdrawTask(Tasks tasks, Clock clock) {
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<HumanTask> execute(Command command) {
    Objects.requireNonNull(command, "command");
    CommandContext context = command.context();
    WriteSubject write = WriteSubject.ofTask(command.workspace(),
        command.task(), context);
    return TaskWrites.retrying(tasks, write, () -> TaskLookup
        .require(tasks, command.workspace(), command.task()).flatMap(task -> {
          Authorship by = new Authorship(command.workspace(), context.actor(),
              context.key(), clock.instant());
          return TaskWrites.save(tasks, command.workspace(),
              task.withdraw(command.run(), command.activation(),
                  command.reason(), by),
              context);
        }));
  }
}
