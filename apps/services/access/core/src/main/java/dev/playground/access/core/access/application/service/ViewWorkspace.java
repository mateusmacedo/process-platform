package dev.playground.access.core.access.application.service;

import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.Profile;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import dev.playground.access.core.access.domain.port.out.People;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;

public final class ViewWorkspace {

  // WHY: cada membro custa uma leitura do perfil; o teto evita disparar todas
  // de uma vez num workspace grande.
  private static final int CONCURRENCY = 4;
  private static final Profile UNKNOWN = new Profile("", "");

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
        .map(person -> new WorkspaceMember(membership, profileOf(person)));
  }

  private static Profile profileOf(Person person) {
    if (person == null) {
      return UNKNOWN;
    }
    return person.profile();
  }
}
