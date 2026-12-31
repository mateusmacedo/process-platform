package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskPriority;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Troca a prioridade da tarefa pela API, com a permissão {@code tasks:assign},
 * a de quem distribui as tarefas.
 */
public final class ChangeTaskPriority {

  public static final TaskPermission REQUIRED = TaskPermission.ASSIGN;

  public record Command(TaskTarget target, TaskPriority priority,
      Revision read,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(read, "read");
      Objects.requireNonNull(priority, "priority");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Tasks tasks;
  private final Clock clock;

  public ChangeTaskPriority(Grants grants, Tasks tasks, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<HumanTask> execute(Command command) {
    Objects.requireNonNull(command, "command");
    TaskTarget target = command.target();
    return grants.in(target.workspace()).flatMap(granted -> {
      granted.require(REQUIRED);
      CommandContext context = command.request()
          .by(Actor.of(granted.person()));
      return TaskWrites.retrying(tasks, target.subject(context),
          () -> TaskLookup
              .require(tasks, target.workspace(), target.task())
              .invoke(task -> task.requireRevision(command.read()))
              .flatMap(task -> TaskWrites.save(tasks, target.workspace(),
                  task.prioritize(command.priority(),
                      authorship(target, context)),
                  context)));
    });
  }

  private Authorship authorship(TaskTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
