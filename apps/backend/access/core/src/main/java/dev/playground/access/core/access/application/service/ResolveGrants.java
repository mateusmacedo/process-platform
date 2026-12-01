package dev.playground.access.core.access.application.service;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Grants;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import dev.playground.access.core.access.domain.port.out.Roles;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;
import java.util.Objects;
import java.util.Optional;

public final class ResolveGrants {

  private final Workspaces workspaces;
  private final Roles roles;
  private final Memberships memberships;

  public ResolveGrants(Workspaces workspaces, Roles roles,
      Memberships memberships) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  public Uni<Grants> execute(Actor actor, WorkspaceId id) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(id, "id");
    return workspaces.find(id).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Workspace não encontrado"))
        .flatMap(workspace -> roles.in(id)
            .flatMap(found -> memberships.find(id, actor.person())
                .map(membership -> Grants.of(workspace, found, actor,
                    Optional.ofNullable(membership)))));
  }
}
