package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.MANAGER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static dev.processplatform.access.core.application.service.LegalWorkspace.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.RoleId;

class AssignMemberTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final AssignMember assignMember = new AssignMember(
      legal.resolveGrants, legal.people, legal.memberships, legal.groups,
      legal.receipts);

  @Test
  void addsAPersonWhoWasNotAMember() {
    WorkspaceMember added = await(once(assignMember.execute(
        new AssignMember.Command(actor(BIA), ID, CAIO, Set.of(READER),
            legal.memberRevision(CAIO)),
        fresh())));

    assertEquals(new Membership(ID, CAIO, Set.of(READER), 1),
        added.membership());
    assertEquals(new Profile("Caio Reis", "caio@example.com"),
        added.profile());
    assertEquals(added.membership(), await(legal.memberships.find(ID, CAIO)));
  }

  @Test
  void changesTheRolesOfAMemberOverTheVersionThatWasRead() {
    legal.join(CAIO, READER);

    WorkspaceMember changed = await(once(assignMember.execute(
        new AssignMember.Command(actor(ANA), ID, CAIO, Set.of(MANAGER),
            legal.memberRevision(CAIO)),
        fresh())));

    assertEquals(new Membership(ID, CAIO, Set.of(MANAGER), 2),
        changed.membership());
  }

  @Test
  void keepsTheGroupsAndTheAttributesWhenTheRolesChange() {
    legal.join(CAIO, READER);
    DirectoryGroup sales = legal.group("g-sales", GroupKind.GROUP, "Vendas",
        CAIO);
    legal.group("g-legal", GroupKind.UNIT, "Jurídico", ANA);
    MemberAttributes south = new MemberAttributes(Map.of("regiao", "Sul"));
    await(legal.memberships.save(
        await(legal.memberships.find(ID, CAIO)).withAttributes(south)));

    WorkspaceMember changed = await(once(assignMember.execute(
        new AssignMember.Command(actor(ANA), ID, CAIO, Set.of(MANAGER),
            legal.memberRevision(CAIO)),
        fresh())));

    assertEquals(Set.of(MANAGER), changed.membership().roles());
    assertEquals(south, changed.membership().attributes());
    assertEquals(Set.of(MANAGER), legal.memberships.lastGranted);
    assertEquals(List.of(sales), changed.groups());
  }

  @Test
  void savesNothingWhenTheDomainRefuses() {
    assertFails(Code.FORBIDDEN, once(assignMember.execute(
        new AssignMember.Command(actor(BIA), ID, ANA, Set.of(READER),
            legal.memberRevision(ANA)),
        fresh())));

    assertEquals(1, await(legal.memberships.find(ID, ANA)).version());
  }

  @Test
  void refusesWithoutMemberManagementWhetherThePersonExistsOrNot() {
    legal.join(CAIO, READER);

    AccessError existing = failureOf(once(assignMember.execute(
        new AssignMember.Command(actor(CAIO), ID, BIA, Set.of(READER),
            legal.memberRevision(BIA)),
        fresh())));
    AccessError unknown = failureOf(once(assignMember.execute(
        new AssignMember.Command(actor(CAIO), ID, new PersonId("p-new"),
            Set.of(READER), legal.memberRevision(new PersonId("p-new"))),
        fresh())));

    assertEquals(Code.FORBIDDEN, existing.code());
    assertEquals(existing.code(), unknown.code());
    assertEquals(existing.getMessage(), unknown.getMessage());
  }

  @Test
  void refusesAnUnknownRoleBeforeLookingForThePerson() {
    assertFails(Code.INVALID_INPUT,
        once(assignMember.execute(new AssignMember.Command(actor(ANA), ID,
            new PersonId("p-new"), Set.of(new RoleId("r-unknown")),
            legal.memberRevision(new PersonId("p-new"))), fresh())));
  }

  @Test
  void reportsAPersonWhoNeverSignedIn() {
    assertFails(Code.NOT_FOUND,
        once(assignMember.execute(new AssignMember.Command(actor(ANA), ID,
            new PersonId("p-new"), Set.of(READER),
            legal.memberRevision(new PersonId("p-new"))), fresh())));

    assertNull(await(legal.memberships.find(ID, new PersonId("p-new"))));
  }
}
