package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.WorkspaceId;

class ViewMemberTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final ViewMember viewMember = new ViewMember(legal.resolveGrants,
      legal.memberships, legal.people);

  @Test
  void showsAMemberWithTheNameAndEmailToAnotherMember() {
    WorkspaceMember member = await(viewMember.execute(actor(BIA), ID, ANA));

    assertEquals(ANA, member.membership().person());
    assertEquals(new Profile("Ana Souza", "ana@example.com"),
        member.profile());
  }

  @Test
  void showsAMemberToAMemberWhoDoesNotManageMembers() {
    legal.join(CAIO, READER);

    WorkspaceMember member = await(viewMember.execute(actor(CAIO), ID, BIA));

    assertEquals(BIA, member.membership().person());
    assertEquals("Bia Lima", member.profile().name());
  }

  @Test
  void showsAnEmptyProfileForAMemberMissingFromTheRegistry() {
    PersonId gone = new PersonId("p-gone");
    legal.join(gone, READER);

    WorkspaceMember member = await(viewMember.execute(ROOT, ID, gone));

    assertEquals(new Profile("", ""), member.profile());
  }

  @Test
  void reportsWhoDoesNotParticipateAsNotFound() {
    assertFails(Code.NOT_FOUND, viewMember.execute(actor(ANA), ID, CAIO));
  }

  @Test
  void refusesWhoAsksWithoutParticipating() {
    assertFails(Code.FORBIDDEN, viewMember.execute(actor(CAIO), ID, ANA));
  }

  @Test
  void reportsAnUnknownWorkspace() {
    assertFails(Code.NOT_FOUND,
        viewMember.execute(ROOT, new WorkspaceId("w-unknown"), ANA));
  }

  @Test
  void reportsADeactivatedPersonAsNotParticipating() {
    await(legal.people.changeActive(ANA, false));

    assertFails(Code.NOT_FOUND, viewMember.execute(actor(BIA), ID, ANA));
  }
}
