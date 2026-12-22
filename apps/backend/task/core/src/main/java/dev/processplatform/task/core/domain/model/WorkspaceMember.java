package dev.processplatform.task.core.domain.model;

import java.util.Objects;
import java.util.Set;

/**
 * A pessoa que participa do workspace, confirmada pelo {@code access} na hora
 * do pedido, com os papéis que ela tem nele agora.
 */
public record WorkspaceMember(WorkspaceId workspace, PersonId person,
    Set<RoleId> roles) {

  public WorkspaceMember {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    roles = Set.copyOf(roles);
  }
}
