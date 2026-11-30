package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.ANA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.CAIO;
import static dev.playground.access.core.access.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.playground.access.core.access.application.service.LegalWorkspace.READER;
import static dev.playground.access.core.access.application.service.LegalWorkspace.WORKSPACE;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ListMyWorkspacesTest {

  private static final Workspace ALPHA = new Workspace(new WorkspaceId("w-a"),
      "Alpha");
  private static final RoleId ALPHA_ADMIN = new RoleId("r-alpha");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ListMyWorkspaces listMyWorkspaces = new ListMyWorkspaces(
      legal.workspaces, legal.roles, legal.memberships);

  @Test
  void givesEachWorkspaceByNameWithThePermissionsOfTheRoles() {
    await(legal.workspaces.create(ALPHA, Role.administrator(ALPHA_ADMIN)));
    await(legal.memberships
        .save(Membership.create(ALPHA.id(), BIA, Set.of(ALPHA_ADMIN))));

    assertEquals(
        List.of(new WorkspaceAccess(ALPHA, Permission.all()),
            new WorkspaceAccess(WORKSPACE, MANAGER_PERMISSIONS)),
        await(listMyWorkspaces.execute(BIA)));
  }

  @Test
  void leavesOutWorkspacesThePersonIsNotIn() {
    await(legal.workspaces.create(ALPHA, Role.administrator(ALPHA_ADMIN)));
    legal.join(CAIO, READER);

    assertEquals(
        List.of(new WorkspaceAccess(WORKSPACE, Set.of(Permission.BOARDS_READ))),
        await(listMyWorkspaces.execute(CAIO)));
  }

  @Test
  void givesNothingToWhoParticipatesInNoWorkspace() {
    assertEquals(List.of(), await(listMyWorkspaces.execute(CAIO)));
  }

  @Test
  void skipsAMembershipWhoseWorkspaceIsGone() {
    legal.workspaces.forget(WORKSPACE.id());

    assertEquals(List.of(), await(listMyWorkspaces.execute(ANA)));
  }
}
