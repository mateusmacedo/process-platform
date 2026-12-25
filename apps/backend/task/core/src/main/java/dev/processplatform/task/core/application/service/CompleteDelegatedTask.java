package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Conclui a tarefa a pedido do {@code board}
 * ({@code task.completion-requested.v1}):
 * a pessoa do contexto levou o cartão filho para a conclusão, e o
 * {@code board} conferiu o {@code tasks:complete} dela. Grava a decisão com o
 * {@code task.decided.v1}; a tarefa que já não está aberta fica como está.
 */
public final class CompleteDelegatedTask {

  /** A tarefa, a execução do elo e o título do cartão filho, para a nota. */
  public record Command(WorkspaceId workspace, TaskId task, RunId run,
      String childTitle, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(childTitle, "childTitle");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Tasks tasks;
  private final Clock clock;
  private final ExpressionEngine expressions;

  public CompleteDelegatedTask(Tasks tasks, Clock clock,
      ExpressionEngine expressions) {
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.expressions = Objects.requireNonNull(expressions, "expressions");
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
              task.completeForChild(command.run(), command.childTitle(), by,
                  expressions),
              context);
        }));
  }
}
