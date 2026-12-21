package dev.playground.access.core.application.service;

import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import dev.playground.access.core.domain.model.Actor;
import dev.playground.access.core.domain.model.Permission;
import dev.playground.access.core.domain.model.Role;
import dev.playground.access.core.domain.model.RoleId;
import dev.playground.access.core.domain.model.WorkspaceId;
import dev.playground.access.core.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;

public final class CreateRole {

  public record Command(Actor actor, WorkspaceId workspace, String name,
      Set<Permission> permissions) {
  }

  private final ResolveGrants resolveGrants;
  private final Roles roles;
  private final Supplier<RoleId> newRoleId;

  public CreateRole(ResolveGrants resolveGrants, Roles roles,
      Supplier<RoleId> newRoleId) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.newRoleId = Objects.requireNonNull(newRoleId, "newRoleId");
  }

  public Uni<Role> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .map(grants -> grants.newRole(newRoleId.get(), command.name(),
            command.permissions()))
        .flatMap(role -> roles.save(command.workspace(), role));
  }
}
