package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RejectionReason;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Aplica na tarefa a recusa da decisão pelo workflow
 * ({@code run.decision-rejected.v1}): pela pausa ou pela decisão que não cabe
 * na etapa, a tarefa volta à decisão (a segunda, com o texto da recusa); pelo
 * fim da execução ou pela etapa já resolvida, fica superada. A recusa
 * repetida, ou de uma tarefa que já não está decidida, não muda nada.
 */
public final class ApplyDecisionRejection {

  /** NOTE: {@code message} é o texto da recusa, quando o workflow o manda. */
  public record Command(WorkspaceId workspace, TaskId task,
      RejectionReason reason, Optional<String> message,
      CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(task, "task");
      Objects.requireNonNull(reason, "reason");
      Objects.requireNonNull(message, "message");
      Objects.requireNonNull(context, "context");
    }

    public Command(WorkspaceId workspace, TaskId task, RejectionReason reason,
        CommandContext context) {
      this(workspace, task, reason, Optional.empty(), context);
    }
  }

  private final Tasks tasks;
  private final Clock clock;

  public ApplyDecisionRejection(Tasks tasks, Clock clock) {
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
              task.rejectDecision(command.reason(), command.message(), by),
              context);
        }));
  }
}
