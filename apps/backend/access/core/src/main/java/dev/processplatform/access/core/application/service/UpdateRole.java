package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;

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
