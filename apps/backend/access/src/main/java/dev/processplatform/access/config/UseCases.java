package dev.processplatform.access.config;

import java.time.Clock;
import java.util.UUID;

import dev.processplatform.access.core.application.service.AgentAdmissions;
import dev.processplatform.access.core.application.service.AssignMember;
import dev.processplatform.access.core.application.service.ChangeMemberAttributes;
import dev.processplatform.access.core.application.service.CheckWorkspaceStatus;
import dev.processplatform.access.core.application.service.CreateAgent;
import dev.processplatform.access.core.application.service.CreateGroup;
import dev.processplatform.access.core.application.service.CreatePerson;
import dev.processplatform.access.core.application.service.CreateRole;
import dev.processplatform.access.core.application.service.CreateWorkspace;
import dev.processplatform.access.core.application.service.DeactivatePerson;
import dev.processplatform.access.core.application.service.DeleteGroup;
import dev.processplatform.access.core.application.service.DeleteRole;
import dev.processplatform.access.core.application.service.DeleteWorkspace;
import dev.processplatform.access.core.application.service.GrantPlatformAdmin;
import dev.processplatform.access.core.application.service.IdentifyPerson;
import dev.processplatform.access.core.application.service.InvitePerson;
import dev.processplatform.access.core.application.service.ListAgents;
import dev.processplatform.access.core.application.service.ListJoinedWorkspaces;
import dev.processplatform.access.core.application.service.ListMemberPermissions;
import dev.processplatform.access.core.application.service.ListMyWorkspaces;
import dev.processplatform.access.core.application.service.ListPlatformAdmins;
import dev.processplatform.access.core.application.service.ListRecentWorkspaces;
import dev.processplatform.access.core.application.service.ListWorkspaces;
import dev.processplatform.access.core.application.service.ReactivatePerson;
import dev.processplatform.access.core.application.service.RefreshProfile;
import dev.processplatform.access.core.application.service.RemoveMember;
import dev.processplatform.access.core.application.service.RenameWorkspace;
import dev.processplatform.access.core.application.service.ResolveDirectory;
import dev.processplatform.access.core.application.service.ResolveGrants;
import dev.processplatform.access.core.application.service.RevokePlatformAdmin;
import dev.processplatform.access.core.application.service.SaveRecentWorkspace;
import dev.processplatform.access.core.application.service.SearchPeople;
import dev.processplatform.access.core.application.service.Supervisions;
import dev.processplatform.access.core.application.service.SwitchAgentOperators;
import dev.processplatform.access.core.application.service.UpdateAgent;
import dev.processplatform.access.core.application.service.UpdateGroup;
import dev.processplatform.access.core.application.service.UpdateRole;
import dev.processplatform.access.core.application.service.ViewAgent;
import dev.processplatform.access.core.application.service.ViewAgentOperators;
import dev.processplatform.access.core.application.service.ViewMember;
import dev.processplatform.access.core.application.service.ViewWorkspace;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.AgentOperatorsSettings;
import dev.processplatform.access.core.domain.port.out.Agents;
import dev.processplatform.access.core.domain.port.out.CommandReceipts;
import dev.processplatform.access.core.domain.port.out.Groups;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.IdentityProfiles;
import dev.processplatform.access.core.domain.port.out.Memberships;
import dev.processplatform.access.core.domain.port.out.People;
import dev.processplatform.access.core.domain.port.out.RecentWorkspaces;
import dev.processplatform.access.core.domain.port.out.Roles;
import dev.processplatform.access.core.domain.port.out.Workspaces;
import dev.processplatform.agent.profiles.ClasspathAgentProfiles;
import dev.processplatform.agent.profiles.domain.port.out.AgentProfiles;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.RefusalCounter;

import io.quarkus.runtime.StartupEvent;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container.
 */
@ApplicationScoped
public class UseCases {

  /** A medida dos pedidos que a API responde com erro, por código. */
  @Produces
  @ApplicationScoped
  RefusalCounter refusals() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return refusal -> metrics.count(MetricLines.REQUEST_REFUSALS, 1,
        refusal.properties());
  }

  @Produces
  @ApplicationScoped
  IdentifyPerson identifyPerson(People people, Memberships memberships,
      IdentityProfiles profiles) {
    return new IdentifyPerson(people, memberships, profiles,
        () -> new PersonId(newId()));
  }

  @Produces
  @ApplicationScoped
  RefreshProfile refreshProfile(IdentifyPerson identifyPerson, People people,
      IdentityProfiles profiles) {
    return new RefreshProfile(identifyPerson, people, profiles);
  }

  @Produces
  @ApplicationScoped
  ResolveGrants resolveGrants(Workspaces workspaces, Roles roles,
      Memberships memberships) {
    return new ResolveGrants(workspaces, roles, memberships);
  }

  @Produces
  @ApplicationScoped
  CreateWorkspace createWorkspace(Workspaces workspaces,
      CommandReceipts receipts) {
    return new CreateWorkspace(workspaces, () -> new WorkspaceId(newId()),
        () -> new RoleId(newId()), receipts);
  }

  @Produces
  @ApplicationScoped
  ListMyWorkspaces listMyWorkspaces(Workspaces workspaces, Roles roles,
      Memberships memberships) {
    return new ListMyWorkspaces(workspaces, roles, memberships);
  }

  @Produces
  @ApplicationScoped
  ListWorkspaces listWorkspaces(Workspaces workspaces,
      ListMyWorkspaces listMyWorkspaces) {
    return new ListWorkspaces(workspaces, listMyWorkspaces);
  }

  @Produces
  @ApplicationScoped
  ListJoinedWorkspaces listJoinedWorkspaces(Workspaces workspaces,
      ListMyWorkspaces listMyWorkspaces) {
    return new ListJoinedWorkspaces(workspaces, listMyWorkspaces);
  }

  @Produces
  @ApplicationScoped
  ListRecentWorkspaces listRecentWorkspaces(RecentWorkspaces recents) {
    return new ListRecentWorkspaces(recents);
  }

  @Produces
  @ApplicationScoped
  SaveRecentWorkspace saveRecentWorkspace(ResolveGrants resolveGrants,
      RecentWorkspaces recents, CommandReceipts receipts) {
    return new SaveRecentWorkspace(resolveGrants, recents, receipts);
  }

  @Produces
  @ApplicationScoped
  ViewWorkspace viewWorkspace(ResolveGrants resolveGrants,
      Memberships memberships, People people, Groups groups) {
    return new ViewWorkspace(resolveGrants, memberships, people, groups);
  }

  @Produces
  @ApplicationScoped
  CheckWorkspaceStatus checkWorkspaceStatus(Workspaces workspaces) {
    return new CheckWorkspaceStatus(workspaces);
  }

  @Produces
  @ApplicationScoped
  ListMemberPermissions listMemberPermissions(Workspaces workspaces,
      Memberships memberships, Roles roles, People people,
      IdentityAdministration identities) {
    return new ListMemberPermissions(workspaces, memberships, roles, people,
        identities);
  }

  @Produces
  @ApplicationScoped
  ResolveDirectory resolveDirectory(Workspaces workspaces, Roles roles,
      Memberships memberships, Groups groups, People people) {
    return new ResolveDirectory(workspaces, roles, memberships, groups, people);
  }

  @Produces
  @ApplicationScoped
  ViewMember viewMember(ResolveGrants resolveGrants, Memberships memberships,
      People people, Groups groups) {
    return new ViewMember(resolveGrants, memberships, people, groups);
  }

  @Produces
  @ApplicationScoped
  SearchPeople searchPeople(ListMyWorkspaces listMyWorkspaces,
      People people) {
    return new SearchPeople(listMyWorkspaces, people);
  }

  @Produces
  @ApplicationScoped
  CreateRole createRole(ResolveGrants resolveGrants, Roles roles,
      CommandReceipts receipts) {
    return new CreateRole(resolveGrants, roles, () -> new RoleId(newId()),
        receipts);
  }

  @Produces
  @ApplicationScoped
  RenameWorkspace renameWorkspace(ResolveGrants resolveGrants,
      Workspaces workspaces, CommandReceipts receipts) {
    return new RenameWorkspace(resolveGrants, workspaces, receipts);
  }

  @Produces
  @ApplicationScoped
  DeleteWorkspace deleteWorkspace(ResolveGrants resolveGrants,
      Workspaces workspaces, Clock clock, CommandReceipts receipts) {
    return new DeleteWorkspace(resolveGrants, workspaces, clock, receipts);
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  UpdateRole updateRole(ResolveGrants resolveGrants, Roles roles,
      CommandReceipts receipts) {
    return new UpdateRole(resolveGrants, roles, receipts);
  }

  @Produces
  @ApplicationScoped
  DeleteRole deleteRole(ResolveGrants resolveGrants, Roles roles,
      Memberships memberships, CommandReceipts receipts) {
    return new DeleteRole(resolveGrants, roles, memberships, receipts);
  }

  @Produces
  @ApplicationScoped
  CreateGroup createGroup(ResolveGrants resolveGrants,
      Memberships memberships, Groups groups, CommandReceipts receipts) {
    return new CreateGroup(resolveGrants, memberships, groups,
        () -> new GroupId(newId()), receipts);
  }

  @Produces
  @ApplicationScoped
  UpdateGroup updateGroup(ResolveGrants resolveGrants,
      Memberships memberships, Groups groups, CommandReceipts receipts) {
    return new UpdateGroup(resolveGrants, memberships, groups, receipts);
  }

  @Produces
  @ApplicationScoped
  DeleteGroup deleteGroup(ResolveGrants resolveGrants, Groups groups,
      CommandReceipts receipts) {
    return new DeleteGroup(resolveGrants, groups, receipts);
  }

  @Produces
  @ApplicationScoped
  ChangeMemberAttributes changeMemberAttributes(ResolveGrants resolveGrants,
      Memberships memberships, People people, Groups groups,
      CommandReceipts receipts) {
    return new ChangeMemberAttributes(resolveGrants, memberships, people,
        groups, receipts);
  }

  @Produces
  @ApplicationScoped
  AssignMember assignMember(ResolveGrants resolveGrants, People people,
      Memberships memberships, Groups groups, CommandReceipts receipts) {
    return new AssignMember(resolveGrants, people, memberships, groups,
        receipts);
  }

  @Produces
  @ApplicationScoped
  RemoveMember removeMember(ResolveGrants resolveGrants,
      Memberships memberships, Groups groups, Agents agents,
      CommandReceipts receipts) {
    return new RemoveMember(resolveGrants, memberships, groups, agents,
        receipts);
  }

  @Produces
  @ApplicationScoped
  CreatePerson createPerson(IdentityAdministration identities,
      People people, CommandReceipts receipts) {
    return new CreatePerson(identities, people, () -> new PersonId(newId()),
        receipts);
  }

  @Produces
  @ApplicationScoped
  InvitePerson invitePerson(ResolveGrants resolveGrants,
      IdentityAdministration identities, People people,
      Memberships memberships, Clock clock, CommandReceipts receipts) {
    return new InvitePerson(resolveGrants, identities, people, memberships,
        () -> new PersonId(newId()), clock, receipts);
  }

  @Produces
  @ApplicationScoped
  ListPlatformAdmins listPlatformAdmins(IdentityAdministration identities,
      People people) {
    return new ListPlatformAdmins(identities, people);
  }

  @Produces
  @ApplicationScoped
  GrantPlatformAdmin grantPlatformAdmin(IdentityAdministration identities,
      People people, CommandReceipts receipts) {
    return new GrantPlatformAdmin(identities, people, receipts);
  }

  @Produces
  @ApplicationScoped
  RevokePlatformAdmin revokePlatformAdmin(IdentityAdministration identities,
      People people, CommandReceipts receipts) {
    return new RevokePlatformAdmin(identities, people, receipts);
  }

  @Produces
  @ApplicationScoped
  DeactivatePerson deactivatePerson(IdentityAdministration identities,
      People people, CommandReceipts receipts) {
    return new DeactivatePerson(identities, people, receipts);
  }

  @Produces
  @ApplicationScoped
  ReactivatePerson reactivatePerson(IdentityAdministration identities,
      People people, CommandReceipts receipts) {
    return new ReactivatePerson(identities, people, receipts);
  }

  // WHY: a leitura na partida faz um catálogo de perfis quebrado impedir o
  // serviço de subir, em vez de falhar no primeiro pedido.
  void readAgentProfiles(@Observes StartupEvent event,
      AgentProfiles profiles) {
    profiles.all();
  }

  @Produces
  @ApplicationScoped
  AgentProfiles agentProfiles() {
    return new ClasspathAgentProfiles();
  }

  @Produces
  @ApplicationScoped
  Supervisions supervisions(Memberships memberships, People people) {
    return new Supervisions(memberships, people);
  }

  @Produces
  @ApplicationScoped
  AgentAdmissions agentAdmissions(Supervisions supervisions,
      AgentProfiles profiles) {
    return new AgentAdmissions(supervisions, profiles);
  }

  @Produces
  @ApplicationScoped
  ListAgents listAgents(ResolveGrants resolveGrants, Agents agents,
      Supervisions supervisions) {
    return new ListAgents(resolveGrants, agents, supervisions);
  }

  @Produces
  @ApplicationScoped
  ViewAgent viewAgent(ResolveGrants resolveGrants, Agents agents,
      Supervisions supervisions) {
    return new ViewAgent(resolveGrants, agents, supervisions);
  }

  @Produces
  @ApplicationScoped
  CreateAgent createAgent(ResolveGrants resolveGrants,
      AgentAdmissions admissions, Agents agents, CommandReceipts receipts,
      Supervisions supervisions) {
    return new CreateAgent(resolveGrants, admissions, agents,
        () -> new AgentId(newId()), receipts, supervisions);
  }

  @Produces
  @ApplicationScoped
  UpdateAgent updateAgent(ResolveGrants resolveGrants,
      AgentAdmissions admissions, Agents agents, CommandReceipts receipts,
      Supervisions supervisions) {
    return new UpdateAgent(resolveGrants, admissions, agents, receipts,
        supervisions);
  }

  @Produces
  @ApplicationScoped
  ViewAgentOperators viewAgentOperators(ResolveGrants resolveGrants,
      AgentOperatorsSettings settings) {
    return new ViewAgentOperators(resolveGrants, settings);
  }

  @Produces
  @ApplicationScoped
  SwitchAgentOperators switchAgentOperators(ResolveGrants resolveGrants,
      AgentOperatorsSettings settings, CommandReceipts receipts) {
    return new SwitchAgentOperators(resolveGrants, settings, receipts);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
