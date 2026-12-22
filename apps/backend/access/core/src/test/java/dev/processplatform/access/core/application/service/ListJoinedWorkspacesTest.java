package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.WORKSPACE;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class ListJoinedWorkspacesTest {

  private static final Workspace ALPHA = new Workspace(new WorkspaceId("w-a"),
      "alpha");
  private static final Workspace ZETA = new Workspace(new WorkspaceId("w-z"),
      "Zeta");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ListJoinedWorkspaces listJoinedWorkspaces = new ListJoinedWorkspaces(
      legal.workspaces, new ListMyWorkspaces(legal.workspaces, legal.roles,
          legal.memberships));

  @BeforeEach
  void createWorkspacesNobodyJoined() {
    for (Workspace workspace : List.of(ZETA, ALPHA)) {
      await(legal.workspaces.create(workspace,
          Role.administrator(new RoleId("r-" + workspace.id().value()))));
    }
  }

  @Test
  void givesThePlatformAdministratorEveryWorkspaceByNameAsAdministrator() {
    assertEquals(
        List.of(new WorkspaceAccess(ALPHA, Permission.all()),
            new WorkspaceAccess(WORKSPACE, Permission.all()),
            new WorkspaceAccess(ZETA, Permission.all())),
        await(listJoinedWorkspaces.execute(ROOT)));
  }

  @Test
  void givesEveryoneElseOnlyTheWorkspacesTheyAreIn() {
    assertEquals(List.of(new WorkspaceAccess(WORKSPACE, MANAGER_PERMISSIONS)),
        await(listJoinedWorkspaces.execute(actor(BIA))));
  }

  @Test
  void givesNothingToWhoIsInNoWorkspace() {
    assertEquals(List.of(), await(listJoinedWorkspaces.execute(actor(CAIO))));
  }
}
