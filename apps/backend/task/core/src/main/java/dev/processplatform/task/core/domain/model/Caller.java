package dev.processplatform.task.core.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * Quem pede, como a regra de elegibilidade e de visibilidade da tarefa o vê: a
 * pessoa, os papéis que ela tem agora no workspace e se ela distribui as
 * tarefas ({@code tasks:assign}).
 *
 * <p>
 * NOTE: os papéis vêm do {@code access} a cada pedido; quem monta o valor pode
 * deixá-los vazios quando a resposta não depende deles (a tarefa de uma
 * pessoa, a sem responsável ou quem distribui as tarefas).
 */
public record Caller(PersonId person, Set<RoleId> roles, boolean assigns) {

  public Caller {
    Objects.requireNonNull(person, "person");
    roles = Set.copyOf(roles);
  }

  /** Quem pede, pelas permissões do pedido e os papéis lidos do access. */
  public static Caller of(WorkspaceGrants granted, Set<RoleId> roles) {
    return new Caller(granted.person(), roles,
        granted.permissions().contains(TaskPermission.ASSIGN));
  }
}
