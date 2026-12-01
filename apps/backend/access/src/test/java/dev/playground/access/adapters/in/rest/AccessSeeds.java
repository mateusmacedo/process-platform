package dev.playground.access.adapters.in.rest;

import dev.playground.access.adapters.out.persistence.InMemoryMemberships;
import dev.playground.access.adapters.out.persistence.InMemoryPeople;
import dev.playground.access.adapters.out.persistence.InMemoryRoles;
import dev.playground.access.adapters.out.persistence.InMemoryWorkspaces;
import dev.playground.access.core.access.domain.model.ExternalIdentity;
import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Person;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Profile;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Set;
import java.util.UUID;

@ApplicationScoped
public class AccessSeeds {

  static final String ISSUER = "https://issuer.test/pool";

  private final InMemoryPeople people;
  private final InMemoryWorkspaces workspaces;
  private final InMemoryRoles roles;
  private final InMemoryMemberships memberships;

  AccessSeeds(InMemoryPeople people, InMemoryWorkspaces workspaces,
      InMemoryRoles roles, InMemoryMemberships memberships) {
    this.people = people;
    this.workspaces = workspaces;
    this.roles = roles;
    this.memberships = memberships;
  }

  PersonId person(String name) {
    return person(name, "");
  }

  PersonId person(String name, String email) {
    Person person = new Person(new PersonId(newId()),
        new Profile(name, email));
    ExternalIdentity identity = new ExternalIdentity(ISSUER, "sub-" + newId());
    return people.register(person, identity).await().indefinitely().id();
  }

  WorkspaceId workspace(String name) {
    WorkspaceId id = new WorkspaceId(newId());
    workspaces.create(new Workspace(id, name),
        Role.administrator(new RoleId(newId()))).await().indefinitely();
    return id;
  }

  void member(WorkspaceId workspace, PersonId person, Permission granted) {
    Role role = roles.save(workspace,
        Role.create(new RoleId(newId()), "Papel de teste", Set.of(granted)))
        .await().indefinitely();
    memberships.save(Membership.create(workspace, person, Set.of(role.id())))
        .await().indefinitely();
  }

  static String uniqueName(String prefix) {
    return prefix + " " + newId().substring(0, 8);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
