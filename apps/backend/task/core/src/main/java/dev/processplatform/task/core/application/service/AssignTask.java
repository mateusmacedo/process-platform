package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Troca o responsável da tarefa pela API, com a permissão
 * {@code tasks:assign}, e a solta de quem a tinha assumido. A pessoa escolhida
 * precisa participar do workspace agora ({@code assignee_not_member} quando
 * não); o papel não é conferido, porque o {@code access} já recusa o que não
 * existe na hora de dar o papel a alguém.
 */
public final class AssignTask {

  public static final TaskPermission REQUIRED = TaskPermission.ASSIGN;

  private static final String NOT_MEMBER = "A pessoa escolhida não participa"
      + " deste espaço de trabalho.";

  public record Command(TaskTarget target, TaskAssignee assignee,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(assignee, "assignee");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final People people;
  private final Tasks tasks;
  private final Clock clock;

  public AssignTask(Grants grants, People people, Tasks tasks, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.people = Objects.requireNonNull(people, "people");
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
      return memberOrRefused(target.workspace(), command.assignee())
          .chain(() -> TaskWrites.retrying(() -> TaskLookup
              .require(tasks, target.workspace(), target.task())
              .flatMap(task -> TaskWrites.save(tasks, target.workspace(),
                  task.reassign(command.assignee(),
                      authorship(target, context)),
                  context))));
    });
  }

  private Uni<Void> memberOrRefused(WorkspaceId workspace,
      TaskAssignee assignee) {
    if (!(assignee instanceof TaskAssignee.Person chosen)) {
      return Uni.createFrom().voidItem();
    }
    return people.member(workspace, chosen.person()).onItem().ifNull()
        .failWith(() -> TaskError.assigneeNotMember(NOT_MEMBER))
        .replaceWithVoid();
  }

  private Authorship authorship(TaskTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
