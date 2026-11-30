package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ROOT;
import static dev.playground.access.core.access.application.service.LegalWorkspace.WORKSPACE;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListWorkspacesTest {

  private static final Workspace ALPHA = new Workspace(new WorkspaceId("w-a"),
      "Alpha");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ListWorkspaces listWorkspaces = new ListWorkspaces(
      legal.workspaces, new ListMyWorkspaces(legal.workspaces, legal.roles,
          legal.memberships));

  @Test
  void givesThePlatformAdministratorEveryWorkspaceByName() {
    await(legal.workspaces.create(ALPHA,
        Role.administrator(new RoleId("r-alpha"))));

    assertEquals(
        List.of(new WorkspaceAccess(ALPHA, Permission.all()),
            new WorkspaceAccess(WORKSPACE, Permission.all())),
        await(listWorkspaces.execute(ROOT)));
  }

  @Test
  void givesEveryoneElseOnlyTheWorkspacesTheyAreIn() {
    await(legal.workspaces.create(ALPHA,
        Role.administrator(new RoleId("r-alpha"))));

    assertEquals(List.of(new WorkspaceAccess(WORKSPACE, MANAGER_PERMISSIONS)),
        await(listWorkspaces.execute(actor(BIA))));
  }
}
