package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Fecha as tarefas da execução encerrada ({@code run.closed.v1}); a superada
 * e a já fechada ficam como estão.
 *
 * <p>
 * NOTE: {@code runVersion} é o {@code aggregateVersion} da mensagem, guardado
 * no registro da execução; a tarefa aberta depois do encerramento já nasce
 * fechada.
 */
public final class CloseRunTasks {

  public record Command(WorkspaceId workspace, RunId run, long runVersion,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(context, "context");
    }
  }

  private final RunTasksUpdate update;

  public CloseRunTasks(Tasks tasks, Clock clock) {
    this.update = new RunTasksUpdate(tasks, clock);
  }

  public Uni<List<HumanTask>> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return update.apply(command.workspace(), command.run(),
        command.context(), status -> status.ended(command.runVersion()),
        HumanTask::close);
  }
}
