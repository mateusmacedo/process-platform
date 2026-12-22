package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.WORKSPACE;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;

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
  void ordersByNameIgnoringCaseAndBreaksTiesById() {
    Workspace lowerAlpha = new Workspace(new WorkspaceId("w-z"), "alpha");
    RoleId lowerAlphaAdmin = new RoleId("r-alpha-z");
    await(legal.workspaces.create(lowerAlpha,
        Role.administrator(lowerAlphaAdmin)));
    await(legal.workspaces.create(ALPHA, Role.administrator(ALPHA_ADMIN)));
    await(legal.memberships.save(
        Membership.create(lowerAlpha.id(), BIA, Set.of(lowerAlphaAdmin))));
    await(legal.memberships
        .save(Membership.create(ALPHA.id(), BIA, Set.of(ALPHA_ADMIN))));

    List<String> ids = await(listMyWorkspaces.execute(BIA)).stream()
        .map(access -> access.workspace().id().value()).toList();

    assertEquals(List.of("w-a", "w-z", WORKSPACE.id().value()), ids);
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
