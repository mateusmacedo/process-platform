package dev.playground.integration.core.domain.model;

import java.util.Set;

import dev.playground.integration.core.IntegrationError;

/** O que a pessoa do pedido pode fazer no workspace, lido do {@code access}. */
public record WorkspaceGrants(WorkspaceId workspace, PersonId person,
    Set<IntegrationPermission> permissions) {

  public WorkspaceGrants {
    permissions = Set.copyOf(permissions);
  }

  public void require(IntegrationPermission permission) {
    if (!permissions.contains(permission)) {
      throw IntegrationError.forbidden();
    }
  }
}
