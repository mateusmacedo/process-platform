package dev.playground.access.core.access.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.access.core.AccessError;
import dev.playground.access.core.access.domain.model.Actor;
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
import io.smallrye.mutiny.Uni;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

/**
 * NOTE: o workspace Jurídico tem três papéis: o administrador, um gestor que
 * cuida de papéis e membros mas só edita quadros, e um leitor. Ana administra,
 * Bia é gestora, Caio existe mas não participa, e Root administra a plataforma.
 */
class LegalWorkspace {

  static final Duration TIMEOUT = Duration.ofSeconds(2);
  static final WorkspaceId ID = new WorkspaceId("w-legal");
  static final Workspace WORKSPACE = new Workspace(ID, "Jurídico");
  static final RoleId ADMIN = new RoleId("r-admin");
  static final RoleId MANAGER = new RoleId("r-manager");
  static final RoleId READER = new RoleId("r-reader");
  static final Set<Permission> MANAGER_PERMISSIONS = EnumSet.of(
      Permission.ROLES_MANAGE, Permission.MEMBERS_MANAGE,
      Permission.BOARDS_READ, Permission.BOARDS_UPDATE);
  static final PersonId ANA = new PersonId("p-ana");
  static final PersonId BIA = new PersonId("p-bia");
  static final PersonId CAIO = new PersonId("p-caio");
  static final Actor ROOT = new Actor(new PersonId("p-root"), true);

  final InMemoryRoles roles = new InMemoryRoles();
  final InMemoryWorkspaces workspaces = new InMemoryWorkspaces(roles);
  final InMemoryMemberships memberships = new InMemoryMemberships();
  final InMemoryPeople people = new InMemoryPeople();
  final ResolveGrants resolveGrants = new ResolveGrants(workspaces, roles,
      memberships);

  LegalWorkspace() {
    await(workspaces.create(WORKSPACE, Role.administrator(ADMIN)));
    await(roles.save(ID, Role.create(MANAGER, "Gestor", MANAGER_PERMISSIONS)));
    await(roles.save(ID,
        Role.create(READER, "Leitor", Set.of(Permission.BOARDS_READ))));
    register(ANA, new Profile("Ana Souza", "ana@example.com"));
    register(BIA, new Profile("Bia Lima", "bia@example.com"));
    register(CAIO, new Profile("Caio Reis", "caio@example.com"));
    join(ANA, ADMIN);
    join(BIA, MANAGER);
  }

  static Actor actor(PersonId person) {
    return new Actor(person, false);
  }

  static <T> T await(Uni<T> uni) {
    return uni.await().atMost(TIMEOUT);
  }

  static void assertFails(AccessError.Code code, Uni<?> uni) {
    AccessError error = assertThrows(AccessError.class, () -> await(uni));
    assertEquals(code, error.code());
  }

  private void register(PersonId person, Profile profile) {
    await(people.register(new Person(person, profile),
        new ExternalIdentity("https://issuer.test/pool", person.value())));
  }

  void join(PersonId person, RoleId... assigned) {
    await(memberships.save(Membership.create(ID, person, Set.of(assigned))));
  }
}
