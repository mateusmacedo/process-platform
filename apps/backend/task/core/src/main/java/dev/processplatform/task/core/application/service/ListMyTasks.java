package dev.processplatform.task.core.application.service;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Grants;
import dev.processplatform.task.core.domain.port.out.People;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;

/**
 * Lista a caixa de quem pede no workspace, com a permissão {@code tasks:read}:
 * as tarefas da própria pessoa, as de cada papel que ela tem agora e as sem
 * responsável, num estado ou em todos, em páginas de
 * {@link ListTasks#PAGE_SIZE}.
 *
 * <p>
 * NOTE: os papéis são lidos do {@code access} a cada página, então o papel
 * ganho ou perdido vale na leitura seguinte.
 */
public final class ListMyTasks {

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(WorkspaceId workspace, Optional<TaskState> state,
      String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(state, "state");
    }
  }

  private final Grants grants;
  private final Callers callers;
  private final Tasks tasks;

  public ListMyTasks(Grants grants, People people, Tasks tasks) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.callers = new Callers(people);
    this.tasks = Objects.requireNonNull(tasks, "tasks");
  }

  public Uni<ListTasks.Page> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(callers::withRoles)
        .flatMap(caller -> tasks.assigned(command.workspace(),
            listing(command, caller)))
        .map(found -> new ListTasks.Page(found.tasks(), found.nextCursor()));
  }

  private static Tasks.AssigneeListing listing(Command command,
      Caller caller) {
    Set<TaskAssignee> assignees = new HashSet<>();
    assignees.add(TaskAssignee.person(caller.person()));
    assignees.add(TaskAssignee.anyone());
    for (RoleId role : caller.roles()) {
      assignees.add(TaskAssignee.role(role));
    }
    return new Tasks.AssigneeListing(assignees, command.state(),
        command.cursor(), ListTasks.PAGE_SIZE);
  }
}
