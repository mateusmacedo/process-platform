package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceDeleted;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

class DeleteWorkspaceTest {

  private static final Instant NOW = Instant.parse("2026-12-17T01:42:08Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final String REQUEST = "req-delete";

  private final LegalWorkspace legal = new LegalWorkspace();
  private final DeleteWorkspace deleteWorkspace = new DeleteWorkspace(
      legal.resolveGrants, legal.workspaces, CLOCK, legal.receipts);
  private final ListMyWorkspaces listMine = new ListMyWorkspaces(
      legal.workspaces, legal.roles, legal.memberships);

  private DeleteWorkspace.Command deletion(Actor actor,
      WorkspaceId workspace) {
    return new DeleteWorkspace.Command(actor, workspace, REQUEST,
        legal.workspaceRevision(workspace));
  }

  private void deleteAsAna() {
    await(once(deleteWorkspace.execute(deletion(actor(ANA), ID), fresh())));
  }

  @Test
  void deletesAnEmptyWorkspaceSoNobodyFindsItAnymore() {
    deleteAsAna();

    assertNull(await(legal.workspaces.find(ID)));
    assertEquals(List.of(), await(legal.workspaces.all()));
  }

  @Test
  void recordsTheDeletionWithWhoDeletedWhenAndTheRequest() {
    deleteAsAna();

    assertEquals(
        List.of(new WorkspaceDeleted(ID, ANA, NOW, REQUEST)),
        legal.workspaces.deletions());
  }

  @Test
  void recordsThePlatformAdministratorAsWhoDeleted() {
    await(once(deleteWorkspace.execute(deletion(ROOT, ID), fresh())));

    assertEquals(ROOT.person(),
        legal.workspaces.deletions().get(0).deletedBy());
  }

  @Test
  void recordsNoDeletionWhenTheRequestIsRefused() {
    assertFails(Code.FORBIDDEN,
        once(deleteWorkspace.execute(deletion(actor(BIA), ID), fresh())));

    assertEquals(List.of(), legal.workspaces.deletions());
  }

  @Test
  void deletesAWorkspaceThatHasRolesAndMembersAndKeepsTheirData() {
    deleteAsAna();

    assertEquals(3, await(legal.roles.in(ID)).size());
    assertEquals(2, await(legal.memberships.in(ID)).size());
  }

  @Test
  void removesTheWorkspaceFromWhatThePersonJoined() {
    deleteAsAna();

    assertEquals(List.of(), await(listMine.execute(ANA)));
  }

  @Test
  void removesTheWorkspaceFromTheListsOfThePlatformAdministrator() {
    deleteAsAna();

    ListJoinedWorkspaces joined = new ListJoinedWorkspaces(legal.workspaces,
        listMine);
    ListWorkspaces everything = new ListWorkspaces(legal.workspaces,
        listMine);
    assertEquals(List.of(), await(joined.execute(ROOT)));
    assertEquals(List.of(), await(everything
        .execute(new ListWorkspaces.Command(ROOT, null))).workspaces());
  }

  @Test
  void leavesTheGrantsReportingTheWorkspaceAsUnknown() {
    deleteAsAna();

    assertFails(Code.NOT_FOUND, legal.resolveGrants.execute(ROOT, ID));
    assertFails(Code.NOT_FOUND, legal.resolveGrants.execute(actor(ANA), ID));
  }

  @Test
  void reportsAWorkspaceThatWasAlreadyDeletedAsUnknown() {
    deleteAsAna();

    assertFails(Code.NOT_FOUND, once(deleteWorkspace
        .execute(deletion(actor(ANA), ID), fresh())));
  }

  @Test
  void keepsOtherWorkspacesVisible() {
    WorkspaceId other = new WorkspaceId("w-other");
    await(legal.workspaces.create(new Workspace(other, "Vendas"),
        Role.administrator(new RoleId("r-other"))));

    deleteAsAna();

    assertEquals(List.of(other), await(legal.workspaces.all()).stream()
        .map(Workspace::id).toList());
  }

  @Test
  void letsThePlatformAdministratorDeleteAWorkspaceTheyDoNotJoin() {
    await(once(deleteWorkspace.execute(deletion(ROOT, ID), fresh())));

    assertNull(await(legal.workspaces.find(ID)));
  }

  @Test
  void refusesWhoDoesNotHoldWorkspaceManageAndDeletesNothing() {
    assertFails(Code.FORBIDDEN, once(deleteWorkspace
        .execute(deletion(actor(BIA), ID), fresh())));

    assertEquals(WORKSPACE, await(legal.workspaces.find(ID)));
  }

  @Test
  void refusesWhoDoesNotParticipate() {
    assertFails(Code.FORBIDDEN, once(deleteWorkspace
        .execute(deletion(actor(CAIO), ID), fresh())));
  }

  @Test
  void reportsAnUnknownWorkspaceToThePlatformAdministrator() {
    assertFails(Code.NOT_FOUND, once(deleteWorkspace.execute(
        deletion(ROOT, new WorkspaceId("w-ghost")), fresh())));
  }

  @Test
  void reportsAConflictWhenTheWorkspaceChangedSinceItWasRead() {
    InMemoryWorkspaces stale = new InMemoryWorkspaces(new InMemoryRoles()) {
      @Override
      public Uni<Workspace> find(WorkspaceId id) {
        return Uni.createFrom().item(WORKSPACE);
      }
    };
    await(stale.create(WORKSPACE, Role.administrator(LegalWorkspace.ADMIN)));
    await(stale.save(WORKSPACE));
    DeleteWorkspace outdated = new DeleteWorkspace(
        new ResolveGrants(stale, legal.roles, legal.memberships), stale,
        CLOCK, legal.receipts);

    assertFails(Code.CONFLICT,
        once(outdated.execute(deletion(ROOT, ID), fresh())));
  }

  @Test
  void marksTheWorkspaceAsDeletedWithoutChangingItsName() {
    Workspace deleted = WORKSPACE.markedDeleted();

    assertTrue(deleted.deleted());
    assertEquals(WORKSPACE.name(), deleted.name());
    assertFalse(WORKSPACE.renamedTo("Novo").deleted());
  }
}
