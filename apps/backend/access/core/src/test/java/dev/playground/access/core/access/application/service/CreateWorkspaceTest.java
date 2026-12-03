package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.ANA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ROOT;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.assertFails;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.access.core.AccessError.Code;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import java.util.List;
import org.junit.jupiter.api.Test;

class CreateWorkspaceTest {

  private static final WorkspaceId NEW_ID = new WorkspaceId("w-new");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final CreateWorkspace createWorkspace = new CreateWorkspace(
      legal.workspaces, () -> NEW_ID, () -> new RoleId("r-new-admin"));

  @Test
  void storesTheWorkspaceWithItsAdministratorRole() {
    WorkspaceAccess created = await(
        createWorkspace.execute(ROOT, " Financeiro "));

    assertEquals(new WorkspaceAccess(new Workspace(NEW_ID, "Financeiro"),
        Permission.all()), created);
    assertEquals(created.workspace(), await(legal.workspaces.find(NEW_ID)));
    List<Role> roles = await(legal.roles.in(NEW_ID));
    assertEquals(List.of(Role.ADMINISTRATOR_NAME),
        roles.stream().map(Role::name).toList());
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    assertFails(Code.FORBIDDEN,
        createWorkspace.execute(actor(ANA), "Financeiro"));
  }

  @Test
  void rejectsAWorkspaceWithoutAName() {
    assertFails(Code.INVALID_INPUT, createWorkspace.execute(ROOT, " "));
  }
}
