package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * A pessoa assume a tarefa pela API, com a permissão {@code tasks:complete}, se
 * responde por ela ({@code not_eligible} quando não). De duas pessoas
 * assumindo ao mesmo tempo, a que grava depois relê a tarefa já assumida e
 * recebe {@code task_already_claimed}; assumir de novo a que já é da pessoa
 * não grava nada.
 */
public final class ClaimTask {

  public static final TaskPermission REQUIRED = TaskPermission.COMPLETE;

  public record Command(TaskTarget target, CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;
  private final Clock clock;

  public ClaimTask(Grants grants, People people, Tasks tasks, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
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
              .flatMap(task -> callers.actingOn(granted, task)
                  .flatMap(caller -> TaskWrites.save(tasks, target.workspace(),
                      task.claim(caller, authorship(target, context)),
                      context))));
    });
  }

  private Authorship authorship(TaskTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
