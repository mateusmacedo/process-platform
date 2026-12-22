package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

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

  // WHY: a participação vem antes da leitura do workspace (ADR 0033): quem não
  // participa recebe o mesmo 403 para o workspace que existe e para o que não
  // existe. Só quem administra a plataforma, que vê todos, recebe o 404.
  public Uni<Grants> execute(Actor actor, WorkspaceId id) {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(id, "id");
    return memberships.find(id, actor.person()).map(Optional::ofNullable)
        .invoke(membership -> Grants.requireParticipation(actor, membership))
        .flatMap(membership -> grantsIn(id, actor, membership));
  }

  private Uni<Grants> grantsIn(WorkspaceId id, Actor actor,
      Optional<Membership> membership) {
    return workspaces.find(id).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Workspace não encontrado"))
        .flatMap(workspace -> roles.in(id)
            .map(found -> Grants.of(workspace, found, actor, membership)));
  }
}
