package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.PersonId;

class ChangeMemberAttributesTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ChangeMemberAttributes changeAttributes = new ChangeMemberAttributes(
      legal.resolveGrants, legal.memberships, legal.people, legal.groups,
      legal.receipts);

  private ChangeMemberAttributes.Command command(PersonId actor,
      PersonId person, Map<String, String> attributes) {
    return new ChangeMemberAttributes.Command(actor(actor), ID, person,
        new MemberAttributes(attributes), legal.memberRevision(person));
  }

  @Test
  void replacesTheAttributesKeepingTheRolesAndShowsTheGroups() {
    DirectoryGroup sales = legal.group("g-sales", GroupKind.GROUP, "Vendas",
        BIA);

    ChangeMemberAttributes.Changed changed = await(once(changeAttributes
        .execute(command(ANA, BIA, Map.of("regiao", "Sul")), fresh())));

    WorkspaceMember member = changed.member();
    assertEquals(Map.of("regiao", "Sul"),
        member.membership().attributes().values());
    assertEquals(Set.of(MANAGER), member.membership().roles());
    assertEquals(2, member.membership().version());
    assertEquals(List.of(sales), member.groups());
    assertEquals("Bia Lima", member.profile().name());
    assertEquals(member.membership(), await(legal.memberships.find(ID, BIA)));
  }

  @Test
  void reportsTheKeysThatChanged() {
    await(once(changeAttributes.execute(
        command(ANA, BIA, Map.of("regiao", "Sul", "filial", "Curitiba")),
        fresh())));

    ChangeMemberAttributes.Changed changed = await(once(changeAttributes
        .execute(command(ANA, BIA, Map.of("regiao", "Sul", "turno", "1")),
            fresh())));

    assertEquals(Set.of("filial", "turno"), changed.keys());
  }

  @Test
  void reportsWhoIsNotAMember() {
    assertFails(Code.NOT_FOUND, once(changeAttributes
        .execute(command(ANA, CAIO, Map.of("regiao", "Sul")), fresh())));
  }

  @Test
  void refusesWithoutTheAdministrationWhetherTheMemberExistsOrNot() {
    AccessError existing = failureOf(
        once(changeAttributes.execute(command(BIA, ANA, Map.of()), fresh())));
    AccessError unknown = failureOf(once(changeAttributes
        .execute(command(BIA, new PersonId("p-new"), Map.of()), fresh())));

    assertEquals(Code.FORBIDDEN, existing.code());
    assertEquals(existing.code(), unknown.code());
    assertEquals(existing.getMessage(), unknown.getMessage());
    assertEquals(1, await(legal.memberships.find(ID, ANA)).version());
  }
}
