package dev.playground.access.core.application.service;

import java.util.Objects;

import dev.playground.access.core.domain.model.Actor;
import dev.playground.access.core.domain.model.Grants;
import dev.playground.access.core.domain.model.RoleId;
import dev.playground.access.core.domain.model.WorkspaceId;
import dev.playground.access.core.domain.port.out.Memberships;
import dev.playground.access.core.domain.port.out.Roles;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: o papel é apagado de fato: é cadastro do workspace, e não dado de
 * negócio com retenção. A recusa por papel em uso lê os vínculos antes da
 * gravação; a versão do papel só protege contra edição concorrente do próprio
 * papel.
 */
public final class DeleteRole {

  public record Command(Actor actor, WorkspaceId workspace, RoleId role) {
  }

  private final ResolveGrants resolveGrants;
  private final Roles roles;
  private final Memberships memberships;

  public DeleteRole(ResolveGrants resolveGrants, Roles roles,
      Memberships memberships) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  public Uni<Void> execute(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .flatMap(grants -> delete(grants, command));
  }

  private Uni<Void> delete(Grants grants, Command command) {
    return memberships.in(command.workspace())
        .map(members -> grants.deletedRole(command.role(), members))
        .flatMap(role -> roles.delete(command.workspace(), role));
  }
}
