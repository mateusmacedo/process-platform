package dev.playground.access.core.access.application.service;

import static dev.playground.access.core.access.application.service.LegalWorkspace.ANA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.BIA;
import static dev.playground.access.core.access.application.service.LegalWorkspace.CAIO;
import static dev.playground.access.core.access.application.service.LegalWorkspace.ID;
import static dev.playground.access.core.access.application.service.LegalWorkspace.READER;
import static dev.playground.access.core.access.application.service.LegalWorkspace.actor;
import static dev.playground.access.core.access.application.service.LegalWorkspace.assertFails;
import static dev.playground.access.core.access.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.playground.access.core.AccessError.Code;
import org.junit.jupiter.api.Test;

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
}
