package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER_PERMISSIONS;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.WORKSPACE;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class ViewWorkspaceTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ViewWorkspace viewWorkspace = new ViewWorkspace(
      legal.resolveGrants, legal.memberships, legal.people, legal.groups);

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
  void showsTheGroupsAndTheOnesOfEachMember() {
    DirectoryGroup sales = legal.group("g-sales", GroupKind.GROUP, "Vendas",
        ANA, BIA);
    DirectoryGroup buyer = legal.group("g-buyer", GroupKind.POSITION,
        "Comprador", BIA);

    WorkspaceView view = await(viewWorkspace.execute(actor(BIA), ID));

    assertEquals(List.of(sales, buyer), view.groups());
    assertEquals(List.of(List.of(sales), List.of(sales, buyer)),
        view.members().stream().map(WorkspaceMember::groups).toList());
  }

  @Test
  void leavesOutOfTheGroupWhoDoesNotParticipate() {
    legal.group("g-sales", GroupKind.GROUP, "Vendas", ANA, CAIO);

    WorkspaceView view = await(viewWorkspace.execute(actor(BIA), ID));

    assertEquals(Set.of(ANA), view.groups().getFirst().members());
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
