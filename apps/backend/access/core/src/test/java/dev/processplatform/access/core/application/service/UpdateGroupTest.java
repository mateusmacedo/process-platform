package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;

class UpdateGroupTest {

  private static final GroupId SALES = new GroupId("g-sales");

  private final LegalWorkspace legal = new LegalWorkspace();
  private final UpdateGroup updateGroup = new UpdateGroup(legal.resolveGrants,
      legal.memberships, legal.groups, legal.receipts);

  @BeforeEach
  void createTheGroups() {
    legal.group(SALES.value(), GroupKind.GROUP, "Vendas", ANA);
    legal.group("g-legal", GroupKind.GROUP, "Jurídico");
  }

  private UpdateGroup.Command command(Actor actor, GroupId group,
      String name, PersonId... members) {
    return new UpdateGroup.Command(actor, ID, group, name, Set.of(members),
        legal.groupRevision(group));
  }

  private DirectoryGroup sales() {
    return await(legal.groups.find(ID, SALES));
  }

  @Test
  void savesTheChangeOverTheVersionThatWasRead() {
    DirectoryGroup updated = await(once(updateGroup
        .execute(command(actor(ANA), SALES, "Comercial", BIA), fresh())));

    assertEquals(new DirectoryGroup(SALES, GroupKind.GROUP, "Comercial",
        Set.of(BIA), 2), updated);
    assertEquals(updated, sales());
  }

  @Test
  void keepsItsOwnNameWhenOnlyThePeopleChange() {
    DirectoryGroup updated = await(once(updateGroup
        .execute(command(actor(ANA), SALES, "VENDAS", ANA, BIA), fresh())));

    assertEquals("VENDAS", updated.name());
    assertEquals(Set.of(ANA, BIA), updated.members());
  }

  @Test
  void refusesTheNameOfAnotherGroup() {
    assertFails(Code.GROUP_NAME_TAKEN, once(updateGroup
        .execute(command(actor(ANA), SALES, "jurídico", ANA), fresh())));

    assertEquals("Vendas", sales().name());
  }

  @Test
  void refusesWhoDoesNotParticipateInTheWorkspace() {
    assertFails(Code.INVALID_INPUT, once(updateGroup
        .execute(command(actor(ANA), SALES, "Vendas", CAIO), fresh())));

    assertEquals(Set.of(ANA), sales().members());
  }

  @Test
  void reportsAnUnknownGroup() {
    assertFails(Code.NOT_FOUND, once(updateGroup
        .execute(command(actor(ANA), new GroupId("g-unknown"), "Vendas"),
            fresh())));
  }

  @Test
  void refusesWithoutTheAdministrationWhetherTheGroupExistsOrNot() {
    AccessError existing = failureOf(once(updateGroup
        .execute(command(actor(BIA), SALES, "Vendas"), fresh())));
    AccessError unknown = failureOf(once(updateGroup
        .execute(command(actor(BIA), new GroupId("g-unknown"), "Vendas"),
            fresh())));

    assertEquals(Code.FORBIDDEN, existing.code());
    assertEquals(existing.code(), unknown.code());
    assertEquals(existing.getMessage(), unknown.getMessage());
    assertEquals(1, sales().version());
  }
}
