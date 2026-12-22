package dev.processplatform.task.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.WorkspaceGrants;
import dev.processplatform.task.core.domain.model.WorkspaceMember;
import dev.processplatform.task.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Quem pede, como a regra da tarefa o vê: as permissões do pedido e, pela
 * porta {@code People}, os papéis que a pessoa tem agora no workspace.
 *
 * <p>
 * WHY: os papéis só mudam a resposta para a tarefa de um papel, e quem
 * distribui as tarefas vê todas; nos outros casos o {@code access} não é
 * consultado outra vez, e o pedido fica só com a consulta das permissões.
 */
final class Callers {

  private final People people;

  Callers(People people) {
    this.people = Objects.requireNonNull(people, "people");
  }

  /** Quem pede, com os papéis lidos do access. */
  Uni<Caller> withRoles(WorkspaceGrants granted) {
    return people.member(granted.workspace(), granted.person())
        .map(member -> Caller.of(granted, rolesOf(member)));
  }

  /** Quem pede para agir na tarefa: os papéis só quando ela é de um papel. */
  Uni<Caller> actingOn(WorkspaceGrants granted, HumanTask task) {
    if (!isOfARole(task)) {
      return Uni.createFrom().item(Caller.of(granted, Set.of()));
    }
    return withRoles(granted);
  }

  /**
   * Quem pede para ver as tarefas: os papéis só quando a pessoa não distribui
   * as tarefas e alguma delas é de um papel.
   */
  Uni<Caller> seeing(WorkspaceGrants granted, List<HumanTask> tasks) {
    Caller withoutRoles = Caller.of(granted, Set.of());
    if (withoutRoles.assigns() || noneOfARole(tasks)) {
      return Uni.createFrom().item(withoutRoles);
    }
    return withRoles(granted);
  }

  private static boolean noneOfARole(List<HumanTask> tasks) {
    for (HumanTask task : tasks) {
      if (isOfARole(task)) {
        return false;
      }
    }
    return true;
  }

  private static boolean isOfARole(HumanTask task) {
    return task.assignee() instanceof TaskAssignee.Role;
  }

  private static Set<RoleId> rolesOf(WorkspaceMember member) {
    if (member == null) {
      return Set.of();
    }
    return member.roles();
  }
}
