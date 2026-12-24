package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;

class DeleteGroupTest {

  private static final GroupId SALES = new GroupId("g-sales");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final DeleteGroup deleteGroup = new DeleteGroup(legal.resolveGrants,
      legal.groups);

  private static DeleteGroup.Command command(PersonId person, GroupId group) {
    return new DeleteGroup.Command(actor(person), ID, group);
  }

  @Test
  void deletesAGroupWithPeopleAndReportsIt() {
    DirectoryGroup stored = legal.group(SALES.value(), GroupKind.GROUP,
        "Vendas", ANA, BIA);

    DirectoryGroup deleted = await(
        deleteGroup.execute(command(ANA, SALES)));

    assertEquals(stored, deleted);
    assertNull(await(legal.groups.find(ID, SALES)));
    assertEquals(1, await(legal.memberships.find(ID, ANA)).version());
  }

  @Test
  void reportsAnUnknownGroup() {
    assertFails(Code.NOT_FOUND, deleteGroup.execute(command(ANA, SALES)));
  }

  @Test
  void refusesWithoutTheAdministrationWhetherTheGroupExistsOrNot() {
    legal.group(SALES.value(), GroupKind.GROUP, "Vendas");

    AccessError existing = failureOf(
        deleteGroup.execute(command(BIA, SALES)));
    AccessError unknown = failureOf(
        deleteGroup.execute(command(BIA, new GroupId("g-unknown"))));

    assertEquals(Code.FORBIDDEN, existing.code());
    assertEquals(existing.code(), unknown.code());
    assertEquals(existing.getMessage(), unknown.getMessage());
    assertEquals(1, await(legal.groups.find(ID, SALES)).version());
  }
}
