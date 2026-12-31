package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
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
      legal.resolveGrants, legal.workspaces, legal.receipts);

  @Test
  void renamesTheWorkspaceOverTheVersionThatWasRead() {
    WorkspaceAccess renamed = await(once(renameWorkspace
        .execute(
            new RenameWorkspace.Command(actor(ANA), ID, "  Contencioso ",
                legal.workspaceRevision(ID)),
            fresh())));

    assertEquals(new Workspace(ID, "Contencioso", 1), renamed.workspace());
    assertEquals(Permission.all(), renamed.permissions());
    assertEquals(renamed.workspace(), await(legal.workspaces.find(ID)));
  }

  @Test
  void renamesAgainOverTheVersionJustSaved() {
    await(once(renameWorkspace
        .execute(
            new RenameWorkspace.Command(actor(ANA), ID, "Primeiro",
                legal.workspaceRevision(ID)),
            fresh())));

    WorkspaceAccess second = await(once(renameWorkspace
        .execute(
            new RenameWorkspace.Command(actor(ANA), ID, "Segundo",
                legal.workspaceRevision(ID)),
            fresh())));

    assertEquals(new Workspace(ID, "Segundo", 2), second.workspace());
  }

  @Test
  void letsThePlatformAdministratorRenameAWorkspaceTheyDoNotJoin() {
    WorkspaceAccess renamed = await(once(renameWorkspace
        .execute(
            new RenameWorkspace.Command(ROOT, ID, "Da plataforma",
                legal.workspaceRevision(ID)),
            fresh())));

    assertEquals("Da plataforma", renamed.workspace().name());
  }

  @Test
  void refusesWhoDoesNotHoldWorkspaceManageAndSavesNothing() {
    assertFails(Code.FORBIDDEN, once(renameWorkspace
        .execute(
            new RenameWorkspace.Command(actor(BIA), ID, "Outro",
                legal.workspaceRevision(ID)),
            fresh())));

    assertEquals(WORKSPACE, await(legal.workspaces.find(ID)));
  }

  @Test
  void refusesWhoDoesNotParticipate() {
    assertFails(Code.FORBIDDEN, once(renameWorkspace
        .execute(
            new RenameWorkspace.Command(actor(CAIO), ID, "Outro",
                legal.workspaceRevision(ID)),
            fresh())));
  }

  @Test
  void refusesTheForbiddenBeforeTheInvalidName() {
    assertFails(Code.FORBIDDEN, once(renameWorkspace
        .execute(new RenameWorkspace.Command(actor(BIA), ID, " ",
            legal.workspaceRevision(ID)), fresh())));
  }

  @Test
  void refusesABlankName() {
    assertFails(Code.INVALID_INPUT, once(renameWorkspace
        .execute(new RenameWorkspace.Command(actor(ANA), ID, " ",
            legal.workspaceRevision(ID)), fresh())));
  }

  @Test
  void refusesANameLongerThanTheLimit() {
    assertFails(Code.INVALID_INPUT, once(renameWorkspace.execute(
        new RenameWorkspace.Command(actor(ANA), ID, "x".repeat(81),
            legal.workspaceRevision(ID)),
        fresh())));
  }

  @Test
  void reportsAnUnknownWorkspaceToThePlatformAdministrator() {
    assertFails(Code.NOT_FOUND, once(renameWorkspace.execute(
        new RenameWorkspace.Command(ROOT, new WorkspaceId("w-ghost"), "X",
            legal.workspaceRevision(new WorkspaceId("w-ghost"))),
        fresh())));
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
        new ResolveGrants(stale, legal.roles, legal.memberships), stale,
        legal.receipts);

    assertFails(Code.CONFLICT, once(outdated
        .execute(new RenameWorkspace.Command(ROOT, ID, "Atrasado",
            legal.workspaceRevision(ID)), fresh())));
  }
}
