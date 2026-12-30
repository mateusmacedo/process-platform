package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

public final class CreateRole {

  public record Command(Actor actor, WorkspaceId workspace, String name,
      Set<Permission> permissions) {
  }

  private final ResolveGrants resolveGrants;
  private final Roles roles;
  private final Supplier<RoleId> newRoleId;
  private final Receipts receipts;

  public CreateRole(ResolveGrants resolveGrants, Roles roles,
      Supplier<RoleId> newRoleId, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.newRoleId = Objects.requireNonNull(newRoleId, "newRoleId");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<Role>> execute(Command command, CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.run(() -> roleManager(command),
        receipt -> receipt.result(Role.class),
        () -> newRole(command).flatMap(role -> roles.save(command.workspace(),
            role, keyed.receipt(role.savedAs(role.version() + 1)))));
  }

  private Uni<Grants> roleManager(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .invoke(Grants::requireRoleManagement);
  }

  private Uni<Role> newRole(Command command) {
    return roleManager(command)
        .map(grants -> grants.newRole(newRoleId.get(), command.name(),
            command.permissions()));
  }
}
