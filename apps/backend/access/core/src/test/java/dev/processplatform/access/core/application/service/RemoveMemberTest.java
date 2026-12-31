package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.PersonId;

class RemoveMemberTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final RemoveMember removeMember = new RemoveMember(
      legal.resolveGrants, legal.memberships, legal.groups, legal.agents,
      legal.receipts);

  @Test
  void removesTheMemberTheDomainAllows() {
    legal.join(CAIO, READER);

    await(once(removeMember.execute(actor(BIA), ID, CAIO,
        legal.memberRevision(CAIO), fresh())));

    assertNull(await(legal.memberships.find(ID, CAIO)));
  }

  @Test
  void takesTheMemberOutOfTheGroupsAndReportsThem() {
    legal.join(CAIO, READER);
    legal.group("g-sales", GroupKind.GROUP, "Vendas", ANA, CAIO);
    DirectoryGroup others = legal.group("g-legal", GroupKind.UNIT, "Jurídico",
        ANA);

    List<DirectoryGroup> left = await(
        once(removeMember.execute(actor(BIA), ID, CAIO,
            legal.memberRevision(CAIO), fresh())));

    assertEquals(List.of(new GroupId("g-sales")),
        left.stream().map(DirectoryGroup::id).toList());
    assertEquals(Set.of(ANA), left.getFirst().members());
    assertEquals(Set.of(ANA), groupOf("g-sales").members());
    assertEquals(others, groupOf("g-legal"));
  }

  @Test
  void removesNothingWhenTheDomainRefuses() {
    legal.group("g-sales", GroupKind.GROUP, "Vendas", ANA);

    assertFails(Code.FORBIDDEN,
        once(removeMember.execute(actor(BIA), ID, ANA,
            legal.memberRevision(ANA), fresh())));

    assertEquals(1, await(legal.memberships.find(ID, ANA)).version());
    assertEquals(Set.of(ANA), groupOf("g-sales").members());
  }

  @Test
  void reportsWhoIsNotAMember() {
    assertFails(Code.NOT_FOUND,
        once(removeMember.execute(actor(ANA), ID, CAIO,
            legal.memberRevision(CAIO), fresh())));
  }

  @Test
  void refusesWithoutMemberManagementWhetherTheMemberExistsOrNot() {
    legal.join(CAIO, READER);

    AccessError existing = failureOf(
        once(removeMember.execute(actor(CAIO), ID, BIA,
            legal.memberRevision(BIA), fresh())));
    AccessError unknown = failureOf(
        once(removeMember.execute(actor(CAIO), ID, new PersonId("p-new"),
            legal.memberRevision(new PersonId("p-new")),
            fresh())));

    assertEquals(Code.FORBIDDEN, existing.code());
    assertEquals(existing.code(), unknown.code());
    assertEquals(existing.getMessage(), unknown.getMessage());
    assertEquals(1, await(legal.memberships.find(ID, BIA)).version());
  }

  private DirectoryGroup groupOf(String id) {
    return await(legal.groups.find(ID, new GroupId(id)));
  }
}
