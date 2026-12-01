package dev.playground.access.core.access.application.service;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;
import java.util.Objects;

public final class RemoveMember {

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;

  public RemoveMember(ResolveGrants resolveGrants, Memberships memberships) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  public Uni<Void> execute(Actor actor, WorkspaceId workspace,
      PersonId person) {
    Objects.requireNonNull(person, "person");
    return resolveGrants.execute(actor, workspace)
        .flatMap(grants -> memberships.find(workspace, person).onItem()
            .ifNull()
            .failWith(() -> AccessError.notFound("Membro não encontrado"))
            .invoke(grants::requireRemovable))
        .flatMap(memberships::remove);
  }
}
