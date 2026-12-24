package dev.processplatform.access.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

public final class ViewWorkspace {

  // WHY: cada membro custa uma leitura do perfil; o teto evita disparar todas
  // de uma vez num workspace grande.
  private static final int CONCURRENCY = 4;

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;
  private final People people;
  private final Groups groups;

  public ViewWorkspace(ResolveGrants resolveGrants, Memberships memberships,
      People people, Groups groups) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.people = Objects.requireNonNull(people, "people");
    this.groups = Objects.requireNonNull(groups, "groups");
  }

  public Uni<WorkspaceView> execute(Actor actor, WorkspaceId id) {
    return resolveGrants.execute(actor, id)
        .flatMap(grants -> memberships.in(id)
            .flatMap(found -> view(grants, found)));
  }

  private Uni<WorkspaceView> view(Grants grants, List<Membership> found) {
    return groups.in(grants.workspace().id())
        .map(stored -> amongParticipants(stored, found))
        .flatMap(directory -> withProfiles(found, directory)
            .map(members -> new WorkspaceView(WorkspaceAccess.of(grants),
                grants.roles(), directory, members)));
  }

  private static List<DirectoryGroup> amongParticipants(
      List<DirectoryGroup> stored, List<Membership> found) {
    Set<PersonId> participants = found.stream().map(Membership::person)
        .collect(Collectors.toSet());
    return stored.stream().map(group -> group.among(participants)).toList();
  }

  private Uni<List<WorkspaceMember>> withProfiles(List<Membership> found,
      List<DirectoryGroup> directory) {
    if (found.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    List<Uni<WorkspaceMember>> lookups = found.stream()
        .map(membership -> withProfile(membership, directory)).toList();
    return Uni.join().all(lookups).usingConcurrencyOf(CONCURRENCY)
        .andFailFast();
  }

  private Uni<WorkspaceMember> withProfile(Membership membership,
      List<DirectoryGroup> directory) {
    return people.find(membership.person())
        .map(person -> WorkspaceMember.of(membership, person, directory));
  }
}
