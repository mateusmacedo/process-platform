package dev.processplatform.task.core.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * A pessoa que participa do workspace, confirmada pelo {@code access} na hora
 * do pedido, com os papéis e os agrupamentos (grupos, cargos e unidades) que
 * ela tem nele agora.
 */
public record WorkspaceMember(WorkspaceId workspace, PersonId person,
    Set<RoleId> roles, Set<GroupRef> groups) {

  public WorkspaceMember {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    roles = Set.copyOf(roles);
    groups = Set.copyOf(groups);
  }
}
