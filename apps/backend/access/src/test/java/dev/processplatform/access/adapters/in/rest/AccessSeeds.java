package dev.processplatform.access.adapters.in.rest;

import java.util.List;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import dev.processplatform.agent.profiles.ClasspathAgentProfiles;
import dev.processplatform.access.core.domain.model.AgentRegistration;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.adapters.out.persistence.InMemoryAgentOperatorsSettings;
import dev.processplatform.access.adapters.out.persistence.InMemoryAgents;
import dev.processplatform.access.adapters.out.identity.InMemoryIdentityAdministration;
import dev.processplatform.access.adapters.out.persistence.InMemoryGroups;
import dev.processplatform.access.adapters.out.persistence.InMemoryMemberships;
import dev.processplatform.access.adapters.out.persistence.InMemoryPeople;
import dev.processplatform.access.adapters.out.persistence.InMemoryRoles;
import dev.processplatform.access.adapters.out.persistence.InMemoryWorkspaces;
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
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class AccessSeeds {

  static final String ISSUER = "https://issuer.test/pool";

  private final InMemoryPeople people;
  private final InMemoryIdentityAdministration identities;
  private final InMemoryWorkspaces workspaces;
  private final InMemoryRoles roles;
  private final InMemoryMemberships memberships;
  private final InMemoryGroups groups;
  private final InMemoryAgents agents;
  private final InMemoryAgentOperatorsSettings agentOperators;

  AccessSeeds(InMemoryPeople people,
      InMemoryIdentityAdministration identities,
      InMemoryWorkspaces workspaces, InMemoryRoles roles,
      InMemoryMemberships memberships, InMemoryGroups groups,
      InMemoryAgents agents, InMemoryAgentOperatorsSettings agentOperators) {
    this.people = people;
    this.identities = identities;
    this.workspaces = workspaces;
    this.roles = roles;
    this.memberships = memberships;
    this.groups = groups;
    this.agents = agents;
    this.agentOperators = agentOperators;
  }

  long workspaceRevision(WorkspaceId workspace) {
    return workspaces.find(workspace).await().indefinitely().version();
  }

  long roleRevision(WorkspaceId workspace, String role) {
    return roles.in(workspace).await().indefinitely().stream()
        .filter(stored -> stored.id().value().equals(role))
        .mapToLong(Role::version).findFirst().orElse(0);
  }

  long groupRevision(WorkspaceId workspace, String group) {
    return groups.in(workspace).await().indefinitely().stream()
        .filter(stored -> stored.id().value().equals(group))
        .mapToLong(DirectoryGroup::version).findFirst().orElse(0);
  }

  long agentRevision(WorkspaceId workspace, String agent) {
    Agent stored = agents.find(workspace, new AgentId(agent)).await()
        .indefinitely();
    return stored == null ? 0 : stored.version();
  }

  long agentOperatorsRevision(WorkspaceId workspace) {
    return agentOperators.find(workspace).await().indefinitely().version();
  }

  AgentId agent(WorkspaceId workspace, PersonId supervisor) {
    Agent seeded = Agent.register(new AgentId(newId()),
        new AgentRegistration(uniqueName("Agente"), supervisor,
            "purpose-triage", 1, "anthropic", List.of("justification"),
            List.of("purpose"), List.of("contribute")),
        new ClasspathAgentProfiles().find("purpose-triage", 1).orElseThrow());
    return agents.seed(workspace, seeded).id();
  }

  long memberRevision(WorkspaceId workspace, PersonId person) {
    Membership stored = memberships.find(workspace, person).await()
        .indefinitely();
    return stored == null ? 0 : stored.version();
  }

  PersonId person(String name) {
    return person(name, "");
  }

  PersonId person(String name, String email) {
    Person person = new Person(new PersonId(newId()),
        new Profile(name, email));
    ExternalIdentity identity = new ExternalIdentity(ISSUER, "sub-" + newId());
    identities.enroll(identity, person.profile());
    return people.register(person, identity).await().indefinitely().id();
  }

  void atTheProvider(String subject, String name, String email) {
    identities.enroll(new ExternalIdentity(ISSUER, subject),
        new Profile(name, email));
  }

  PersonId registered(ExternalIdentity identity) {
    return people.findByIdentity(identity).await().indefinitely().id();
  }

  boolean active(PersonId person) {
    return people.find(person).await().indefinitely().active();
  }

  void markInactive(PersonId person) {
    people.changeActive(person, false).await().indefinitely();
  }

  boolean disabledAtTheProvider(PersonId person) {
    return identities.isDisabled(identityOf(person));
  }

  boolean sessionsEndedAtTheProvider(PersonId person) {
    return identities.hasEndedSessions(identityOf(person));
  }

  private ExternalIdentity identityOf(PersonId person) {
    return people.identityOf(person).await().indefinitely();
  }

  void platformAdmin(PersonId person) {
    identities.addToGroup(identityOf(person));
  }

  void reset() {
    identities.reset();
  }

  WorkspaceId workspace(String name) {
    WorkspaceId id = new WorkspaceId(newId());
    workspaces.create(new Workspace(id, name),
        Role.administrator(new RoleId(newId()))).await().indefinitely();
    return id;
  }

  RoleId role(WorkspaceId workspace, Permission granted) {
    return roles.save(workspace,
        Role.create(new RoleId(newId()), "Papel de teste", Set.of(granted)))
        .await().indefinitely().id();
  }

  void member(WorkspaceId workspace, PersonId person, Permission granted) {
    RoleId role = role(workspace, granted);
    memberships.save(Membership.create(workspace, person, Set.of(role)))
        .await().indefinitely();
  }

  void group(WorkspaceId workspace, String name, PersonId member) {
    groups.add(workspace, DirectoryGroup.create(new GroupId(newId()),
        GroupKind.GROUP, name, Set.of(member))).await().indefinitely();
  }

  String group(WorkspaceId workspace, GroupKind kind, String name,
      PersonId... members) {
    return groups.add(workspace, DirectoryGroup.create(new GroupId(newId()),
        kind, name, Set.of(members))).await().indefinitely().id().value();
  }

  void invited(ExternalIdentity identity, String email, WorkspaceId workspace,
      RoleId role) {
    Person person = Person.invited(new PersonId(newId()),
        new Profile("", email));
    identities.enroll(identity, person.profile());
    people.register(person, identity).await().indefinitely();
    memberships.save(Membership.invite(workspace, person.id(), Set.of(role),
        Instant.parse("2026-12-17T10:00:00Z"))).await().indefinitely();
  }

  boolean pending(WorkspaceId workspace, PersonId person) {
    return memberships.find(workspace, person).await().indefinitely()
        .pending();
  }

  boolean providerKnows(String email) {
    return identities.knows(email);
  }

  static String uniqueName(String prefix) {
    return prefix + " " + newId().substring(0, 8);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
