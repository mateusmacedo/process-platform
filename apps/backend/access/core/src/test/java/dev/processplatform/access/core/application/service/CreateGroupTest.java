package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class CreateGroupTest {

  private static final GroupId NEW_ID = new GroupId("g-new");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final CreateGroup createGroup = new CreateGroup(legal.resolveGrants,
      legal.memberships, legal.groups, () -> NEW_ID);

  private static CreateGroup.Command command(Actor actor, GroupKind kind,
      String name, PersonId... members) {
    return new CreateGroup.Command(actor, ID, kind, name, Set.of(members));
  }

  @Test
  void savesTheGroupWithItsPeople() {
    DirectoryGroup created = await(createGroup.execute(
        command(actor(ANA), GroupKind.POSITION, "Comprador", ANA, BIA)));

    assertEquals(new DirectoryGroup(NEW_ID, GroupKind.POSITION, "Comprador",
        Set.of(ANA, BIA), 1), created);
    assertEquals(List.of(created), await(legal.groups.in(ID)));
  }

  @Test
  void letsThePlatformAdministratorCreateAnEmptyGroup() {
    DirectoryGroup created = await(createGroup.execute(
        command(ROOT, GroupKind.UNIT, "Filial Sul")));

    assertEquals(Set.of(), created.members());
  }

  @Test
  void refusesANameThatAnotherGroupOfTheSameKindHas() {
    legal.group("g-sales", GroupKind.GROUP, "Vendas");

    assertFails(Code.GROUP_NAME_TAKEN, createGroup.execute(
        command(actor(ANA), GroupKind.GROUP, " VENDAS ")));

    assertEquals(1, await(legal.groups.in(ID)).size());
  }

  @Test
  void acceptsTheNameThatAGroupOfAnotherKindHas() {
    legal.group("g-sales", GroupKind.GROUP, "Vendas");

    assertEquals("Vendas", await(createGroup.execute(
        command(actor(ANA), GroupKind.UNIT, "Vendas"))).name());
  }

  @Test
  void refusesWhoDoesNotParticipateInTheWorkspace() {
    assertFails(Code.INVALID_INPUT, createGroup.execute(
        command(actor(ANA), GroupKind.GROUP, "Vendas", ANA, CAIO)));

    assertEquals(List.of(), await(legal.groups.in(ID)));
  }

  @Test
  void refusesWithoutTheAdministrationOfTheWorkspace() {
    assertFails(Code.FORBIDDEN, createGroup.execute(
        command(actor(BIA), GroupKind.GROUP, "Vendas")));
    assertFails(Code.FORBIDDEN, createGroup.execute(
        command(actor(CAIO), GroupKind.GROUP, "Vendas")));
  }

  @Test
  void reportsAnUnknownWorkspaceToThePlatformAdministrator() {
    assertFails(Code.NOT_FOUND,
        createGroup.execute(new CreateGroup.Command(ROOT,
            new WorkspaceId("w-unknown"), GroupKind.GROUP, "Vendas",
            Set.of())));
  }
}
