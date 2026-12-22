package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.WORKSPACE;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class ListWorkspacesTest {

  private static final Workspace ALPHA = new Workspace(new WorkspaceId("w-a"),
      "alpha");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ListWorkspaces listWorkspaces = new ListWorkspaces(
      legal.workspaces, new ListMyWorkspaces(legal.workspaces, legal.roles,
          legal.memberships));

  private void create(Workspace workspace) {
    await(legal.workspaces.create(workspace,
        Role.administrator(new RoleId("r-" + workspace.id().value()))));
  }

  private ListWorkspaces.Page list(Actor actor, String cursor) {
    return await(
        listWorkspaces.execute(new ListWorkspaces.Command(actor, cursor)));
  }

  @Test
  void givesThePlatformAdministratorEveryWorkspaceByNameIgnoringCase() {
    create(ALPHA);

    ListWorkspaces.Page page = list(ROOT, null);

    assertEquals(
        List.of(new WorkspaceAccess(ALPHA, Permission.all()),
            new WorkspaceAccess(WORKSPACE, Permission.all())),
        page.workspaces());
    assertNull(page.nextCursor());
  }

  @Test
  void pagesTheWorkspacesOfThePlatformAdministrator() {
    for (int index = 0; index < ListWorkspaces.PAGE_SIZE; index++) {
      create(new Workspace(new WorkspaceId("w-" + index),
          String.format("Equipe %02d", index)));
    }

    ListWorkspaces.Page first = list(ROOT, null);
    ListWorkspaces.Page second = list(ROOT, first.nextCursor());

    assertEquals(ListWorkspaces.PAGE_SIZE, first.workspaces().size());
    assertEquals(List.of(new WorkspaceAccess(WORKSPACE, Permission.all())),
        second.workspaces());
    assertNull(second.nextCursor());
  }

  @Test
  void givesEveryoneElseOnlyTheWorkspacesTheyAreInOnOnePage() {
    create(ALPHA);

    ListWorkspaces.Page page = list(actor(BIA), null);

    assertEquals(List.of(new WorkspaceAccess(WORKSPACE, MANAGER_PERMISSIONS)),
        page.workspaces());
    assertNull(page.nextCursor());
  }

  @Test
  void treatsABlankCursorAsTheFirstPageForEveryoneElse() {
    assertEquals(1, list(actor(BIA), " ").workspaces().size());
  }

  @Test
  void refusesACursorFromWhoDoesNotAdministerThePlatform() {
    assertFails(Code.INVALID_INPUT, listWorkspaces
        .execute(new ListWorkspaces.Command(actor(BIA), "20")));
  }
}
