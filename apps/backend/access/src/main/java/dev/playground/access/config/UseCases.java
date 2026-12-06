package dev.playground.access.config;

import dev.playground.access.core.application.service.AssignMember;
import dev.playground.access.core.application.service.CreateRole;
import dev.playground.access.core.application.service.CreateWorkspace;
import dev.playground.access.core.application.service.IdentifyPerson;
import dev.playground.access.core.application.service.ListJoinedWorkspaces;
import dev.playground.access.core.application.service.ListMyWorkspaces;
import dev.playground.access.core.application.service.ListWorkspaces;
import dev.playground.access.core.application.service.RemoveMember;
import dev.playground.access.core.application.service.ResolveGrants;
import dev.playground.access.core.application.service.SearchPeople;
import dev.playground.access.core.application.service.UpdateRole;
import dev.playground.access.core.application.service.ViewMember;
import dev.playground.access.core.application.service.ViewWorkspace;
import dev.playground.access.core.domain.model.PersonId;
import dev.playground.access.core.domain.model.RoleId;
import dev.playground.access.core.domain.model.WorkspaceId;
import dev.playground.access.core.domain.port.out.Memberships;
import dev.playground.access.core.domain.port.out.People;
import dev.playground.access.core.domain.port.out.Roles;
import dev.playground.access.core.domain.port.out.Workspaces;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.util.UUID;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container.
 */
@ApplicationScoped
public class UseCases {

  @Produces
  @ApplicationScoped
  IdentifyPerson identifyPerson(People people) {
    return new IdentifyPerson(people, () -> new PersonId(newId()));
  }

  @Produces
  @ApplicationScoped
  ResolveGrants resolveGrants(Workspaces workspaces, Roles roles,
      Memberships memberships) {
    return new ResolveGrants(workspaces, roles, memberships);
  }

  @Produces
  @ApplicationScoped
  CreateWorkspace createWorkspace(Workspaces workspaces) {
    return new CreateWorkspace(workspaces, () -> new WorkspaceId(newId()),
        () -> new RoleId(newId()));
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
  ViewWorkspace viewWorkspace(ResolveGrants resolveGrants,
      Memberships memberships, People people) {
    return new ViewWorkspace(resolveGrants, memberships, people);
  }

  @Produces
  @ApplicationScoped
  ViewMember viewMember(ResolveGrants resolveGrants, Memberships memberships,
      People people) {
    return new ViewMember(resolveGrants, memberships, people);
  }

  @Produces
  @ApplicationScoped
  SearchPeople searchPeople(ListMyWorkspaces listMyWorkspaces,
      People people) {
    return new SearchPeople(listMyWorkspaces, people);
  }

  @Produces
  @ApplicationScoped
  CreateRole createRole(ResolveGrants resolveGrants, Roles roles) {
    return new CreateRole(resolveGrants, roles, () -> new RoleId(newId()));
  }

  @Produces
  @ApplicationScoped
  UpdateRole updateRole(ResolveGrants resolveGrants, Roles roles) {
    return new UpdateRole(resolveGrants, roles);
  }

  @Produces
  @ApplicationScoped
  AssignMember assignMember(ResolveGrants resolveGrants, People people,
      Memberships memberships) {
    return new AssignMember(resolveGrants, people, memberships);
  }

  @Produces
  @ApplicationScoped
  RemoveMember removeMember(ResolveGrants resolveGrants,
      Memberships memberships) {
    return new RemoveMember(resolveGrants, memberships);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
