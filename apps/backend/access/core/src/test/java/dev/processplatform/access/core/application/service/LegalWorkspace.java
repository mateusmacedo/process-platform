package dev.processplatform.access.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExpectedRevision;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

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

  final InMemoryReceipts receipts = new InMemoryReceipts();
  final InMemoryRoles roles = new InMemoryRoles();
  final InMemoryWorkspaces workspaces = new InMemoryWorkspaces(roles);
  final InMemoryGroups groups = new InMemoryGroups();
  final InMemoryMemberships memberships = new InMemoryMemberships(groups);
  final InMemoryAgents agents = new InMemoryAgents(memberships);
  final InMemoryAgentOperatorsSettings agentOperators = new InMemoryAgentOperatorsSettings();
  final InMemoryPeople people = new InMemoryPeople();
  final ResolveGrants resolveGrants = new ResolveGrants(workspaces, roles,
      memberships);

  LegalWorkspace() {
    roles.receipts = receipts;
    workspaces.receipts = receipts;
    groups.receipts = receipts;
    memberships.receipts = receipts;
    people.receipts = receipts;
    agents.receipts = receipts;
    agentOperators.receipts = receipts;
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
    assertEquals(code, failureOf(uni).code());
  }

  static AccessError failureOf(Uni<?> uni) {
    return assertThrows(AccessError.class, () -> await(uni));
  }

  private void register(PersonId person, Profile profile) {
    await(people.register(new Person(person, profile),
        new ExternalIdentity("https://issuer.test/pool", person.value())));
  }

  void join(PersonId person, RoleId... assigned) {
    await(memberships.save(Membership.create(ID, person, Set.of(assigned))));
  }

  DirectoryGroup group(String id, GroupKind kind, String name,
      PersonId... members) {
    return await(groups.add(ID, DirectoryGroup.create(new GroupId(id), kind,
        name, Set.of(members))));
  }

  ExpectedRevision workspaceRevision(WorkspaceId workspace) {
    Workspace stored = await(workspaces.find(workspace));
    return stored == null
        ? ExpectedRevision.absent()
        : new ExpectedRevision(stored.version());
  }

  ExpectedRevision roleRevision(RoleId role) {
    return await(roles.in(ID)).stream()
        .filter(stored -> stored.id().equals(role)).findFirst()
        .map(stored -> new ExpectedRevision(stored.version()))
        .orElse(ExpectedRevision.absent());
  }

  ExpectedRevision groupRevision(GroupId group) {
    return await(groups.in(ID)).stream()
        .filter(stored -> stored.id().equals(group)).findFirst()
        .map(stored -> new ExpectedRevision(stored.version()))
        .orElse(ExpectedRevision.absent());
  }

  ExpectedRevision memberRevision(PersonId person) {
    Membership stored = await(memberships.find(ID, person));
    return stored == null
        ? ExpectedRevision.absent()
        : new ExpectedRevision(stored.version());
  }
}
