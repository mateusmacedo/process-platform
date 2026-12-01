package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.ANA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.CAIO;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ID;
import static dev.playground.access.core.access.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.playground.access.core.access.application.service.LegalWorkspace.READER;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ROOT;
import static dev.playground.access.core.access.application.service.LegalWorkspace.WORKSPACE;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.assertFails;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.playground.access.core.AccessError.Code;
import dev.playground.access.core.access.domain.model.Permission;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Profile;
import dev.playground.access.core.access.domain.model.Role;
import dev.playground.access.core.access.domain.model.RoleId;
import dev.playground.access.core.access.domain.model.Workspace;
import dev.playground.access.core.access.domain.model.WorkspaceId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ViewWorkspaceTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ViewWorkspace viewWorkspace = new ViewWorkspace(
      legal.resolveGrants, legal.memberships, legal.people);

  @Test
  void showsRolesAndMembersToAMember() {
    WorkspaceView view = await(viewWorkspace.execute(actor(BIA), ID));

    assertEquals(new WorkspaceAccess(WORKSPACE, MANAGER_PERMISSIONS),
        view.access());
    assertEquals(3, view.roles().size());
    assertEquals(List.of(ANA, BIA), view.members().stream()
        .map(member -> member.membership().person()).toList());
  }

  @Test
  void showsTheNameAndEmailOfEachMember() {
    WorkspaceView view = await(viewWorkspace.execute(actor(BIA), ID));

    assertEquals(
        List.of(new Profile("Ana Souza", "ana@example.com"),
            new Profile("Bia Lima", "bia@example.com")),
        view.members().stream().map(WorkspaceMember::profile).toList());
  }

  @Test
  void showsAnEmptyProfileForAMemberMissingFromTheRegistry() {
    PersonId gone = new PersonId("p-gone");
    legal.join(gone, READER);

    WorkspaceView view = await(viewWorkspace.execute(ROOT, ID));

    WorkspaceMember member = view.members().stream()
        .filter(found -> found.membership().person().equals(gone)).findFirst()
        .orElseThrow();
    assertEquals(new Profile("", ""), member.profile());
  }

  @Test
  void showsAWorkspaceWithoutMembers() {
    WorkspaceId empty = new WorkspaceId("w-empty");
    await(legal.workspaces.create(new Workspace(empty, "Vazio"),
        Role.administrator(new RoleId("r-empty-admin"))));

    assertEquals(List.of(),
        await(viewWorkspace.execute(ROOT, empty)).members());
  }

  @Test
  void showsAnyWorkspaceToThePlatformAdministrator() {
    assertEquals(Permission.all(),
        await(viewWorkspace.execute(ROOT, ID)).access().permissions());
  }

  @Test
  void refusesWhoDoesNotParticipate() {
    assertFails(Code.FORBIDDEN, viewWorkspace.execute(actor(CAIO), ID));
  }

  @Test
  void reportsAnUnknownWorkspace() {
    assertFails(Code.NOT_FOUND,
        viewWorkspace.execute(ROOT, new WorkspaceId("w-unknown")));
  }
}
