package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.Set;

public final class UpdateRole {

  public record Command(Actor actor, WorkspaceId workspace, RoleId role,
      String name, Set<Permission> permissions) {
  }

  private final ResolveGrants resolveGrants;
  private final Roles roles;

  public UpdateRole(ResolveGrants resolveGrants, Roles roles) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.roles = Objects.requireNonNull(roles, "roles");
  }

  public Uni<Role> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .map(grants -> grants.changedRole(command.role(), command.name(),
            command.permissions()))
        .flatMap(role -> roles.save(command.workspace(), role));
  }
}
