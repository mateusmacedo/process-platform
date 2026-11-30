package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;
import java.util.Objects;

public final class ViewWorkspace {

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;

  public ViewWorkspace(ResolveGrants resolveGrants, Memberships memberships) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  public Uni<WorkspaceView> execute(Actor actor, WorkspaceId id) {
    return resolveGrants.execute(actor, id)
        .flatMap(grants -> memberships.in(id)
            .map(members -> new WorkspaceView(WorkspaceAccess.of(grants),
                grants.roles(), members)));
  }
}
