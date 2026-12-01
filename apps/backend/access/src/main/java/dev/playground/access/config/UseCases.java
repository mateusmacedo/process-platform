package dev.playground.access.config;

import dev.playground.access.core.access.application.service.AssignMember;
import dev.playground.access.core.access.application.service.CreateRole;
import dev.playground.access.core.access.application.service.CreateWorkspace;
import dev.playground.access.core.access.application.service.IdentifyPerson;
import dev.playground.access.core.access.application.service.ListJoinedWorkspaces;
import dev.playground.access.core.access.application.service.ListMyWorkspaces;
import dev.playground.access.core.access.application.service.ListWorkspaces;
import dev.playground.access.core.access.application.service.RemoveMember;
import dev.playground.access.core.access.application.service.ResolveGrants;
import dev.playground.access.core.access.application.service.SearchPeople;
import dev.playground.access.core.access.application.service.UpdateRole;
import dev.playground.access.core.access.application.service.ViewWorkspace;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import dev.playground.access.core.access.domain.port.out.Memberships;
import dev.playground.access.core.access.domain.port.out.People;
import dev.playground.access.core.access.domain.port.out.Roles;
import dev.playground.access.core.access.domain.port.out.Workspaces;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.util.UUID;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. O escopo é {@code @Singleton}, e não
 * {@code @ApplicationScoped}, porque eles são classes finais e não podem ganhar
 * o client proxy que um escopo normal exige.
 */
@ApplicationScoped
public class UseCases {

  @Produces
  @Singleton
  IdentifyPerson identifyPerson(People people) {
    return new IdentifyPerson(people, () -> new PersonId(newId()));
  }

  @Produces
  @Singleton
  ResolveGrants resolveGrants(Workspaces workspaces, Roles roles,
      Memberships memberships) {
    return new ResolveGrants(workspaces, roles, memberships);
  }

  @Produces
  @Singleton
  CreateWorkspace createWorkspace(Workspaces workspaces) {
    return new CreateWorkspace(workspaces, () -> new WorkspaceId(newId()),
        () -> new RoleId(newId()));
  }

  @Produces
  @Singleton
  ListMyWorkspaces listMyWorkspaces(Workspaces workspaces, Roles roles,
      Memberships memberships) {
    return new ListMyWorkspaces(workspaces, roles, memberships);
  }

  @Produces
  @Singleton
  ListWorkspaces listWorkspaces(Workspaces workspaces,
      ListMyWorkspaces listMyWorkspaces) {
    return new ListWorkspaces(workspaces, listMyWorkspaces);
  }

  @Produces
  @Singleton
  ListJoinedWorkspaces listJoinedWorkspaces(Workspaces workspaces,
      ListMyWorkspaces listMyWorkspaces) {
    return new ListJoinedWorkspaces(workspaces, listMyWorkspaces);
  }

  @Produces
  @Singleton
  ViewWorkspace viewWorkspace(ResolveGrants resolveGrants,
      Memberships memberships, People people) {
    return new ViewWorkspace(resolveGrants, memberships, people);
  }

  @Produces
  @Singleton
  SearchPeople searchPeople(ListMyWorkspaces listMyWorkspaces,
      People people) {
    return new SearchPeople(listMyWorkspaces, people);
  }

  @Produces
  @Singleton
  CreateRole createRole(ResolveGrants resolveGrants, Roles roles) {
    return new CreateRole(resolveGrants, roles, () -> new RoleId(newId()));
  }

  @Produces
  @Singleton
  UpdateRole updateRole(ResolveGrants resolveGrants, Roles roles) {
    return new UpdateRole(resolveGrants, roles);
  }

  @Produces
  @Singleton
  AssignMember assignMember(ResolveGrants resolveGrants, People people,
      Memberships memberships) {
    return new AssignMember(resolveGrants, people, memberships);
  }

  @Produces
  @Singleton
  RemoveMember removeMember(ResolveGrants resolveGrants,
      Memberships memberships) {
    return new RemoveMember(resolveGrants, memberships);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
