package dev.processplatform.access.core.application.service;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import io.smallrye.mutiny.Uni;

/**
 * O que uma pessoa pode num workspace, para o serviço que age em nome dela sem
 * o token dela. Sem o token, o grupo da plataforma é lido no provedor, e só
 * para quem não é membro ou tem o convite pendente.
 *
 * <p>
 * NOTE: a falha do provedor segue como {@code identity_unavailable}, e nunca
 * como falta de permissão.
 */
public final class ListMemberPermissions {

  private final Workspaces workspaces;
  private final Memberships memberships;
  private final Roles roles;
  private final People people;
  private final IdentityAdministration identities;

  public ListMemberPermissions(Workspaces workspaces, Memberships memberships,
      Roles roles, People people, IdentityAdministration identities) {
    this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
    this.roles = Objects.requireNonNull(roles, "roles");
    this.people = Objects.requireNonNull(people, "people");
    this.identities = Objects.requireNonNull(identities, "identities");
  }

  public Uni<Set<Permission>> execute(WorkspaceId workspace, PersonId person) {
    return workspaces.find(workspace).onItem().ifNull()
        .failWith(() -> AccessError.notFound("Workspace não encontrado"))
        .flatMap(found -> ofPerson(found, person));
  }

  private Uni<Set<Permission>> ofPerson(Workspace workspace,
      PersonId person) {
    return people.find(person)
        .flatMap(found -> found == null || !found.active()
            ? none()
            : ofActivePerson(workspace, person));
  }

  private Uni<Set<Permission>> ofActivePerson(Workspace workspace,
      PersonId person) {
    return memberships.find(workspace.id(), person)
        .flatMap(membership -> membership == null || membership.pending()
            ? ofPlatformAdmin(workspace, person)
            : ofMember(workspace.id(), membership));
  }

  private Uni<Set<Permission>> ofMember(WorkspaceId workspace,
      Membership membership) {
    return roles.in(workspace)
        .map(found -> Grants.permissionsOf(membership.roles(), found));
  }

  private Uni<Set<Permission>> ofPlatformAdmin(Workspace workspace,
      PersonId person) {
    return identities.platformMembers()
        .flatMap(members -> PlatformMember.inGroup(people, members, person))
        .flatMap(identity -> identity.isPresent()
            ? ofAdmin(workspace, person)
            : none());
  }

  private Uni<Set<Permission>> ofAdmin(Workspace workspace, PersonId person) {
    Actor admin = new Actor(person, true);
    return roles.in(workspace.id()).map(found -> Grants
        .of(workspace, found, admin, Optional.empty()).held());
  }

  private static Uni<Set<Permission>> none() {
    return Uni.createFrom().item(Set.<Permission>of());
  }
}
