package dev.processplatform.access.core.application.service;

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

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.PersonId;

class RemoveMemberTest {

  private final LegalWorkspace legal = new LegalWorkspace();
  private final RemoveMember removeMember = new RemoveMember(
      legal.resolveGrants, legal.memberships);

  @Test
  void removesTheMemberTheDomainAllows() {
    legal.join(CAIO, READER);

    await(removeMember.execute(actor(BIA), ID, CAIO));

    assertNull(await(legal.memberships.find(ID, CAIO)));
  }

  @Test
  void removesNothingWhenTheDomainRefuses() {
    assertFails(Code.FORBIDDEN, removeMember.execute(actor(BIA), ID, ANA));

    assertEquals(1, await(legal.memberships.find(ID, ANA)).version());
  }

  @Test
  void reportsWhoIsNotAMember() {
    assertFails(Code.NOT_FOUND, removeMember.execute(actor(ANA), ID, CAIO));
  }

  @Test
  void refusesWithoutMemberManagementWhetherTheMemberExistsOrNot() {
    legal.join(CAIO, READER);

    AccessError existing = failureOf(
        removeMember.execute(actor(CAIO), ID, BIA));
    AccessError unknown = failureOf(
        removeMember.execute(actor(CAIO), ID, new PersonId("p-new")));

    assertEquals(Code.FORBIDDEN, existing.code());
    assertEquals(existing.code(), unknown.code());
    assertEquals(existing.getMessage(), unknown.getMessage());
    assertEquals(1, await(legal.memberships.find(ID, BIA)).version());
  }
}
