package dev.processplatform.task.core.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * Quem pede, como a regra de elegibilidade e de visibilidade da tarefa o vê: a
 * pessoa, os papéis e os agrupamentos que ela tem agora no workspace e se ela
 * distribui as tarefas ({@code tasks:assign}).
 *
 * <p>
 * NOTE: os papéis e os agrupamentos vêm do {@code access} a cada pedido; quem
 * monta o valor pode deixá-los vazios quando a resposta não depende deles (a
 * tarefa de uma pessoa, a de qualquer membro ou quem distribui as tarefas).
 */
public record Caller(PersonId person, Set<RoleId> roles, Set<GroupRef> groups,
    boolean assigns) {

  public Caller {
    Objects.requireNonNull(person, "person");
    roles = Set.copyOf(roles);
    groups = Set.copyOf(groups);
  }

  /** Quem pede, só pelas permissões do pedido. */
  public static Caller of(WorkspaceGrants granted) {
    return new Caller(granted.person(), Set.of(), Set.of(), assigns(granted));
  }

  /** Quem pede, com os papéis e os agrupamentos lidos do access. */
  public static Caller of(WorkspaceGrants granted, WorkspaceMember member) {
    return new Caller(granted.person(), member.roles(), member.groups(),
        assigns(granted));
  }

  private static boolean assigns(WorkspaceGrants granted) {
    return granted.permissions().contains(TaskPermission.ASSIGN);
  }
}
