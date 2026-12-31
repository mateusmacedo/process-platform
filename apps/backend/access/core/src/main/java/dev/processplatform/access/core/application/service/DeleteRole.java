package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: o papel é apagado de fato: é cadastro do workspace, e não dado de
 * negócio com retenção. A recusa por papel em uso lê os vínculos antes da
 * gravação, e a marca de atribuição do papel, lida antes deles, recusa a
 * exclusão se ele for atribuído entre a leitura e a gravação.
 */
public final class DeleteRole {

  public record Command(Actor actor, WorkspaceId workspace, RoleId role,
      ExpectedRevision revision) {
  }

  private final ResolveGrants resolveGrants;
  private final Roles roles;
  private final Memberships memberships;
  private final Receipts receipts;

  public DeleteRole(ResolveGrants resolveGrants, Roles roles,
      Memberships memberships, Receipts receipts) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Replayable<Void>> execute(Command command, CommandKey key) {
    Objects.requireNonNull(key, "key");
    KeyedCommand keyed = KeyedCommand.of(receipts, command.actor(), key);
    return keyed.runWithoutResponse(
        () -> deletable(command).flatMap(role -> roles
            .delete(command.workspace(), role, keyed.receipt(null))));
  }

  private Uni<Role> deletable(Command command) {
    return resolveGrants.execute(command.actor(), command.workspace())
        .flatMap(grants -> memberships.in(command.workspace())
            .map(members -> grants.deletedRole(command.role(), members)))
        .invoke(role -> command.revision().requireMatches(role.version(),
            "O papel"));
  }
}
