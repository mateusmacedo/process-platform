package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ADMIN;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.WORKSPACE;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class RenameWorkspaceTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final RenameWorkspace renameWorkspace = new RenameWorkspace(
      legal.resolveGrants, legal.workspaces);

  @Test
  void renamesTheWorkspaceOverTheVersionThatWasRead() {
    WorkspaceAccess renamed = await(renameWorkspace
        .execute(
            new RenameWorkspace.Command(actor(ANA), ID, "  Contencioso ")));

    assertEquals(new Workspace(ID, "Contencioso", 1), renamed.workspace());
    assertEquals(Permission.all(), renamed.permissions());
    assertEquals(renamed.workspace(), await(legal.workspaces.find(ID)));
  }

  @Test
  void renamesAgainOverTheVersionJustSaved() {
    await(renameWorkspace
        .execute(new RenameWorkspace.Command(actor(ANA), ID, "Primeiro")));

    WorkspaceAccess second = await(renameWorkspace
        .execute(new RenameWorkspace.Command(actor(ANA), ID, "Segundo")));

    assertEquals(new Workspace(ID, "Segundo", 2), second.workspace());
  }

  @Test
  void letsThePlatformAdministratorRenameAWorkspaceTheyDoNotJoin() {
    WorkspaceAccess renamed = await(renameWorkspace
        .execute(new RenameWorkspace.Command(ROOT, ID, "Da plataforma")));

    assertEquals("Da plataforma", renamed.workspace().name());
  }

  @Test
  void refusesWhoDoesNotHoldWorkspaceManageAndSavesNothing() {
    assertFails(Code.FORBIDDEN, renameWorkspace
        .execute(new RenameWorkspace.Command(actor(BIA), ID, "Outro")));

    assertEquals(WORKSPACE, await(legal.workspaces.find(ID)));
  }

  @Test
  void refusesWhoDoesNotParticipate() {
    assertFails(Code.FORBIDDEN, renameWorkspace
        .execute(new RenameWorkspace.Command(actor(CAIO), ID, "Outro")));
  }

  @Test
  void refusesTheForbiddenBeforeTheInvalidName() {
    assertFails(Code.FORBIDDEN, renameWorkspace
        .execute(new RenameWorkspace.Command(actor(BIA), ID, " ")));
  }

  @Test
  void refusesABlankName() {
    assertFails(Code.INVALID_INPUT, renameWorkspace
        .execute(new RenameWorkspace.Command(actor(ANA), ID, " ")));
  }

  @Test
  void refusesANameLongerThanTheLimit() {
    assertFails(Code.INVALID_INPUT, renameWorkspace.execute(
        new RenameWorkspace.Command(actor(ANA), ID, "x".repeat(81))));
  }

  @Test
  void reportsAnUnknownWorkspaceToThePlatformAdministrator() {
    assertFails(Code.NOT_FOUND, renameWorkspace.execute(
        new RenameWorkspace.Command(ROOT, new WorkspaceId("w-ghost"), "X")));
  }

  @Test
  void reportsAConflictWhenTheWorkspaceChangedSinceItWasRead() {
    InMemoryWorkspaces stale = new InMemoryWorkspaces(new InMemoryRoles()) {
      @Override
      public Uni<Workspace> find(WorkspaceId id) {
        return Uni.createFrom().item(WORKSPACE);
      }
    };
    await(stale.create(WORKSPACE, Role.administrator(ADMIN)));
    await(stale.save(WORKSPACE));
    RenameWorkspace outdated = new RenameWorkspace(
        new ResolveGrants(stale, legal.roles, legal.memberships), stale);

    assertFails(Code.CONFLICT, outdated
        .execute(new RenameWorkspace.Command(ROOT, ID, "Atrasado")));
  }
}
