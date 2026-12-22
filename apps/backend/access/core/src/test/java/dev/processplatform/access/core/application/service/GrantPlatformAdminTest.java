package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;

class GrantPlatformAdminTest {

  private final PlatformFixture fixture = new PlatformFixture();
  private final GrantPlatformAdmin grant = new GrantPlatformAdmin(
      fixture.identities, fixture.people);

  @Test
  void putsThePersonInThePlatformGroup() {
    ExternalIdentity ana = fixture.enroll(ANA, "Ana", "ana@example.com");

    await(grant.execute(ROOT, ANA));

    assertEquals(List.of(ana), List.copyOf(fixture.identities.platformGroup));
  }

  @Test
  void succeedsWhenThePersonAlreadyAdministersThePlatform() {
    ExternalIdentity ana = fixture.enrollAdmin(ANA, "Ana", "ana@example.com");

    await(grant.execute(ROOT, ANA));
    await(grant.execute(ROOT, ANA));

    assertEquals(List.of(ana), List.copyOf(fixture.identities.platformGroup));
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    fixture.enroll(ANA, "Ana", "ana@example.com");

    assertFails(Code.FORBIDDEN, grant.execute(actor(BIA), ANA));
    assertTrue(fixture.identities.platformGroup.isEmpty());
  }

  @Test
  void refusesAnInactivePersonAndKeepsTheGroupUntouched() {
    fixture.enroll(ANA, "Ana", "ana@example.com");
    await(fixture.people.changeActive(ANA, false));

    assertFails(Code.PERSON_INACTIVE, grant.execute(ROOT, ANA));
    assertTrue(fixture.identities.platformGroup.isEmpty());
  }

  @Test
  void answersNotFoundForAnUnknownPerson() {
    assertFails(Code.NOT_FOUND, grant.execute(ROOT, new PersonId("p-ghost")));
  }

  @Test
  void answersNotFoundWhenTheProviderHasNoSuchPerson() {
    ExternalIdentity ana = fixture.enroll(ANA, "Ana", "ana@example.com");
    fixture.identities.people.remove(ana);

    assertFails(Code.IDENTITY_NOT_FOUND, grant.execute(ROOT, ANA));
  }

  @Test
  void answersIdentityUnavailableWhenTheProviderFails() {
    fixture.enroll(ANA, "Ana", "ana@example.com");
    fixture.identities.unavailable = true;

    assertFails(Code.IDENTITY_UNAVAILABLE, grant.execute(ROOT, ANA));
  }
}
