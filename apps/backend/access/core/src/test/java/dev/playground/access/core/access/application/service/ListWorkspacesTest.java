package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ROOT;
import static dev.playground.access.core.access.application.service.LegalWorkspace.WORKSPACE;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.assertFails;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.playground.access.core.AccessError.Code;
import dev.playground.access.core.access.domain.model.Actor;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import java.util.List;
import org.junit.jupiter.api.Test;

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
