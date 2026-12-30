package dev.processplatform.assistance.core.domain.model;

import java.util.Set;

import dev.processplatform.assistance.core.AssistanceError;

/** O que a pessoa do pedido pode fazer no workspace, lido do {@code access}. */
public record WorkspaceGrants(WorkspaceId workspace, PersonId person,
    Set<AssistancePermission> permissions) {

  public WorkspaceGrants {
    permissions = Set.copyOf(permissions);
  }

  public boolean holds(AssistancePermission permission) {
    return permissions.contains(permission);
  }

  public void require(AssistancePermission permission) {
    if (!holds(permission)) {
      throw AssistanceError.forbidden();
    }
  }
}
