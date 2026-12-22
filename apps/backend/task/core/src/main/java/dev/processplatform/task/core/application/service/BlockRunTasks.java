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
 * Bloqueia as tarefas da execução pausada ({@code run.paused.v1}): a aberta
 * deixa de aceitar decisão até a retomada.
 *
 * <p>
 * NOTE: {@code runVersion} é o {@code aggregateVersion} da mensagem; a pausa
 * mais velha que a última pausa ou retomada aplicada não muda nada.
 */
public final class BlockRunTasks {

  public record Command(WorkspaceId workspace, RunId run, long runVersion,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(context, "context");
    }
  }

  private final RunTasksUpdate update;

  public BlockRunTasks(Tasks tasks, Clock clock) {
    this.update = new RunTasksUpdate(tasks, clock);
  }

  public Uni<List<HumanTask>> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return update.apply(command.workspace(), command.run(),
        command.context(), status -> status.paused(command.runVersion()),
        (task, by) -> task.block(command.runVersion(), by));
  }
}
