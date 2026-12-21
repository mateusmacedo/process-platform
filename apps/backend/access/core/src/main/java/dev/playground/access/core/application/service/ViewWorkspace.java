package dev.playground.access.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.playground.access.core.domain.model.Actor;
import dev.playground.access.core.domain.model.Membership;
import dev.playground.access.core.domain.model.WorkspaceId;
import dev.playground.access.core.domain.port.out.Memberships;
import dev.playground.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

public final class ViewWorkspace {

  // WHY: cada membro custa uma leitura do perfil; o teto evita disparar todas
  // de uma vez num workspace grande.
  private static final int CONCURRENCY = 4;

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final People people;

  public ViewWorkspace(ResolveGrants resolveGrants, Memberships memberships,
      People people) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<WorkspaceView> execute(Actor actor, WorkspaceId id) {
    return resolveGrants.execute(actor, id)
        .flatMap(grants -> memberships.in(id).flatMap(this::withProfiles)
            .map(members -> new WorkspaceView(WorkspaceAccess.of(grants),
                grants.roles(), members)));
  }

  private Uni<List<WorkspaceMember>> withProfiles(List<Membership> found) {
    if (found.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    List<Uni<WorkspaceMember>> lookups = found.stream()
        .map(this::withProfile).toList();
    return Uni.join().all(lookups).usingConcurrencyOf(CONCURRENCY)
        .andFailFast();
  }

  private Uni<WorkspaceMember> withProfile(Membership membership) {
    return people.find(membership.person())
        .map(person -> WorkspaceMember.of(membership, person));
  }
}
