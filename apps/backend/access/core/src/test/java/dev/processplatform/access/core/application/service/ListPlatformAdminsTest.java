package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.Profile;

class ListPlatformAdminsTest {

  private final PlatformFixture fixture = new PlatformFixture();
  private final ListPlatformAdmins list = new ListPlatformAdmins(
      fixture.identities, fixture.people);

  @Test
  void listsThePeopleOfThePlatformGroup() {
    fixture.enrollAdmin(BIA, "Bia", "bia@example.com");
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.enroll(CAIO, "Caio", "caio@example.com");

    List<Person> admins = await(list.execute(ROOT));

    assertEquals(List.of(new Person(BIA, new Profile("Bia", "bia@example.com")),
        new Person(ANA, new Profile("Ana", "ana@example.com"))), admins);
  }

  @Test
  void leavesOutWhoIsInTheGroupButWasNeverRegistered() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.identities.platformGroup.add(
        new ExternalIdentity(InMemoryIdentityAdministration.ISSUER, "sub-new"));

    List<Person> admins = await(list.execute(ROOT));

    assertEquals(List.of(ANA), admins.stream().map(Person::id).toList());
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    assertFails(Code.FORBIDDEN, list.execute(actor(ANA)));
  }

  @Test
  void answersIdentityUnavailableWhenTheProviderFails() {
    fixture.identities.unavailable = true;

    assertFails(Code.IDENTITY_UNAVAILABLE, list.execute(ROOT));
  }
}
