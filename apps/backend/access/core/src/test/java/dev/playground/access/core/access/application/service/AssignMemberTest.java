package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.ANA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.CAIO;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ID;
import static dev.playground.access.core.access.application.service.LegalWorkspace.MANAGER;
import static dev.playground.access.core.access.application.service.LegalWorkspace.READER;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.assertFails;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.playground.access.core.AccessError.Code;
import dev.playground.access.core.access.domain.model.Membership;
import dev.playground.access.core.access.domain.model.PersonId;
import dev.playground.access.core.access.domain.model.Profile;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AssignMemberTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final AssignMember assignMember = new AssignMember(
      legal.resolveGrants, legal.people, legal.memberships);

  @Test
  void addsAPersonWhoWasNotAMember() {
    WorkspaceMember added = await(assignMember.execute(
        new AssignMember.Command(actor(BIA), ID, CAIO, Set.of(READER))));

    assertEquals(new Membership(ID, CAIO, Set.of(READER), 1),
        added.membership());
    assertEquals(new Profile("Caio Reis", "caio@example.com"),
        added.profile());
    assertEquals(added.membership(), await(legal.memberships.find(ID, CAIO)));
  }

  @Test
  void changesTheRolesOfAMemberOverTheVersionThatWasRead() {
    legal.join(CAIO, READER);

    WorkspaceMember changed = await(assignMember.execute(
        new AssignMember.Command(actor(ANA), ID, CAIO, Set.of(MANAGER))));

    assertEquals(new Membership(ID, CAIO, Set.of(MANAGER), 2),
        changed.membership());
  }

  @Test
  void savesNothingWhenTheDomainRefuses() {
    assertFails(Code.FORBIDDEN, assignMember.execute(
        new AssignMember.Command(actor(BIA), ID, ANA, Set.of(READER))));

    assertEquals(1, await(legal.memberships.find(ID, ANA)).version());
  }

  @Test
  void reportsAPersonWhoNeverSignedIn() {
    assertFails(Code.NOT_FOUND,
        assignMember.execute(new AssignMember.Command(actor(ANA), ID,
            new PersonId("p-new"), Set.of(READER))));

    assertNull(await(legal.memberships.find(ID, new PersonId("p-new"))));
  }
}
