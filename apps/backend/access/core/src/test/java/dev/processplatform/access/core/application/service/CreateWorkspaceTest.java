package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class CreateWorkspaceTest {

  private static final WorkspaceId NEW_ID = new WorkspaceId("w-new");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final CreateWorkspace createWorkspace = new CreateWorkspace(
      legal.workspaces, () -> NEW_ID, () -> new RoleId("r-new-admin"),
      legal.receipts);

  @Test
  void storesTheWorkspaceWithItsAdministratorRole() {
    WorkspaceAccess created = await(
        once(createWorkspace.execute(ROOT, " Financeiro ", fresh())));

    assertEquals(
        new WorkspaceAccess(new Workspace(NEW_ID, "Financeiro").savedAs(1),
            Permission.all()),
        created);
    assertEquals(created.workspace().savedAs(0),
        await(legal.workspaces.find(NEW_ID)));
    List<Role> roles = await(legal.roles.in(NEW_ID));
    assertEquals(List.of(Role.ADMINISTRATOR_NAME),
        roles.stream().map(Role::name).toList());
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    assertFails(Code.FORBIDDEN,
        once(createWorkspace.execute(actor(ANA), "Financeiro", fresh())));
  }

  @Test
  void rejectsAWorkspaceWithoutAName() {
    assertFails(Code.INVALID_INPUT,
        once(createWorkspace.execute(ROOT, " ", fresh())));
  }
}
