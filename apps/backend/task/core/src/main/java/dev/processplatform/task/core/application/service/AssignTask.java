package dev.processplatform.task.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Troca os candidatos da tarefa pela API, com a permissão
 * {@code tasks:assign}, e a solta de quem a tinha assumido. Cada pessoa
 * indicada precisa participar do workspace agora ({@code assignee_not_member}
 * quando não, com as que não participam); o papel e o agrupamento não são
 * conferidos, porque o {@code access} já recusa o que não existe na hora de
 * pôr alguém neles.
 */
public final class AssignTask {

  public static final TaskPermission REQUIRED = TaskPermission.ASSIGN;

  private static final String NOT_MEMBERS = "Quem foi escolhido precisa"
      + " participar deste espaço de trabalho.";
  private static final String NOT_MEMBER = "Não participa deste espaço de"
      + " trabalho.";

  /**
   * WHY: cada pessoa indicada é uma consulta ao {@code access}; o limite evita
   * abrir todas de uma vez.
   */
  private static final int MEMBER_LOOKUPS = 4;

  public record Command(TaskTarget target, TaskCandidates candidates,
      Revision read,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(read, "read");
      Objects.requireNonNull(candidates, "candidates");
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
      return membersOrRefused(target.workspace(), command.candidates())
          .chain(() -> TaskWrites.retrying(tasks, target.subject(context),
              () -> TaskLookup
                  .require(tasks, target.workspace(), target.task())
                  .invoke(task -> task.requireRevision(command.read()))
                  .flatMap(task -> TaskWrites.save(tasks, target.workspace(),
                      task.reassign(command.candidates(),
                          authorship(target, context)),
                      context))));
    });
  }

  private Uni<Void> membersOrRefused(WorkspaceId workspace,
      TaskCandidates candidates) {
    List<Uni<Optional<TaskError.Field>>> lookups = new ArrayList<>();
    for (PersonId person : candidates.people()) {
      lookups.add(people.member(workspace, person)
          .map(member -> refusalOf(person, member)));
    }
    return Uni.join().all(lookups).usingConcurrencyOf(MEMBER_LOOKUPS)
        .andFailFast().invoke(AssignTask::requireNoRefusal).replaceWithVoid();
  }

  /** NOTE: {@code member} é nulo quando a pessoa não participa do workspace. */
  private static Optional<TaskError.Field> refusalOf(PersonId person,
      WorkspaceMember member) {
    if (member != null) {
      return Optional.empty();
    }
    return Optional.of(new TaskError.Field(person.value(), NOT_MEMBER));
  }

  private static void requireNoRefusal(
      List<Optional<TaskError.Field>> refusals) {
    List<TaskError.Field> refused = new ArrayList<>();
    for (Optional<TaskError.Field> refusal : refusals) {
      refusal.ifPresent(refused::add);
    }
    if (!refused.isEmpty()) {
      throw TaskError.assigneeNotMember(NOT_MEMBERS, refused);
    }
  }

  private Authorship authorship(TaskTarget target, CommandContext context) {
    return new Authorship(target.workspace(), context.actor(), context.key(),
        clock.instant());
  }
}
