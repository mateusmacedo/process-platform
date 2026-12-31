package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * A pessoa devolve a tarefa que assumiu, pela API, com a permissão
 * {@code tasks:complete}; a tarefa assumida por outra pessoa recusa com
 * {@code not_assignee}, e a que ninguém assumiu fica como está.
 */
public final class ReleaseTask {

  public static final TaskPermission REQUIRED = TaskPermission.COMPLETE;

  public record Command(TaskTarget target, Revision read,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(read, "read");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Tasks tasks;
  private final Clock clock;

  public ReleaseTask(Grants grants, Tasks tasks, Clock clock) {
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
                  task.releaseClaim(granted.person(),
                      authorship(target, context)),
                  context)));
    });
  }

  private Authorship authorship(TaskTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
