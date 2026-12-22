package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError.Code;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.PersonId;
import io.smallrye.mutiny.Uni;

class DeactivatePersonTest {

  private final PlatformFixture fixture = new PlatformFixture();
  private final DeactivatePerson deactivate = new DeactivatePerson(
      fixture.identities, fixture.people);

  @Test
  void marksThePersonDisablesTheIdentityAndEndsTheSessions() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");

    await(deactivate.execute(ROOT, CAIO));

    assertFalse(fixture.people.people.get(CAIO).active());
    assertTrue(fixture.identities.disabled.contains(caio));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");

    assertFails(Code.FORBIDDEN, deactivate.execute(actor(ANA), CAIO));
    assertTrue(fixture.people.people.get(CAIO).active());
    assertFalse(fixture.identities.disabled.contains(caio));
  }

  @Test
  void answersNotFoundForAnUnknownPerson() {
    assertFails(Code.NOT_FOUND,
        deactivate.execute(ROOT, new PersonId("p-ghost")));
  }

  @Test
  void refusesToDeactivateTheLastAdministrator() {
    ExternalIdentity ana = fixture.enrollAdmin(ANA, "Ana", "ana@example.com");

    assertFails(Code.LAST_PLATFORM_ADMIN, deactivate.execute(ROOT, ANA));
    assertTrue(fixture.people.people.get(ANA).active());
    assertFalse(fixture.identities.disabled.contains(ana));
  }

  @Test
  void deactivatesAnAdministratorWhenAnotherOneKeepsActing() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    ExternalIdentity bia = fixture.enrollAdmin(BIA, "Bia", "bia@example.com");

    await(deactivate.execute(ROOT, BIA));

    assertTrue(fixture.identities.disabled.contains(bia));
    assertTrue(fixture.identities.platformGroup.contains(bia));
  }

  @Test
  void doesNotCountADeactivatedAdministratorAsOneWhoActs() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.enrollAdmin(BIA, "Bia", "bia@example.com");
    await(deactivate.execute(ROOT, BIA));

    assertFails(Code.LAST_PLATFORM_ADMIN, deactivate.execute(ROOT, ANA));
    assertTrue(fixture.people.people.get(ANA).active());
  }

  @Test
  void deactivatesAnAdministratorWhoHasNoWayBackFromThePersonToTheProvider() {
    PlatformFixture legacy = new PlatformFixture(new WithoutWayBack());
    legacy.enrollAdmin(ANA, "Ana", "ana@example.com");
    ExternalIdentity bia = legacy.enrollAdmin(BIA, "Bia", "bia@example.com");

    await(new DeactivatePerson(legacy.identities, legacy.people)
        .execute(ROOT, BIA));

    assertFalse(legacy.people.people.get(BIA).active());
    assertTrue(legacy.identities.disabled.contains(bia));
  }

  @Test
  void answersNotFoundForAPersonWithNoWayBackWhoIsNotInTheGroup() {
    PlatformFixture legacy = new PlatformFixture(new WithoutWayBack());
    legacy.enroll(CAIO, "Caio", "caio@example.com");

    assertFails(Code.NOT_FOUND,
        new DeactivatePerson(legacy.identities, legacy.people)
            .execute(ROOT, CAIO));
    assertTrue(legacy.people.people.get(CAIO).active());
  }

  @Test
  void answersAlreadyInactiveAndReappliesTheProviderOnARepeat() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    await(deactivate.execute(ROOT, CAIO));
    fixture.identities.disabled.remove(caio);
    fixture.identities.signedOut.remove(caio);

    assertFails(Code.ALREADY_INACTIVE, deactivate.execute(ROOT, CAIO));

    assertTrue(fixture.identities.disabled.contains(caio));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void keepsThePersonBarredWhenTheProviderFailsOnDisabling() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    fixture.identities.unavailableOn.add("deactivate");

    assertFails(Code.IDENTITY_UNAVAILABLE, deactivate.execute(ROOT, CAIO));
    assertFalse(fixture.people.people.get(CAIO).active());
    assertFalse(fixture.identities.disabled.contains(caio));

    fixture.identities.unavailableOn.clear();
    assertFails(Code.ALREADY_INACTIVE, deactivate.execute(ROOT, CAIO));
    assertTrue(fixture.identities.disabled.contains(caio));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void keepsThePersonBarredWhenTheProviderFailsOnEndingTheSessions() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    fixture.identities.unavailableOn.add("endSessions");

    assertFails(Code.IDENTITY_UNAVAILABLE, deactivate.execute(ROOT, CAIO));
    assertFalse(fixture.people.people.get(CAIO).active());
    assertTrue(fixture.identities.disabled.contains(caio));
    assertFalse(fixture.identities.signedOut.contains(caio));

    fixture.identities.unavailableOn.clear();
    assertFails(Code.ALREADY_INACTIVE, deactivate.execute(ROOT, CAIO));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void changesNothingWhenTheProviderIsDownFromTheStart() {
    fixture.enroll(CAIO, "Caio", "caio@example.com");
    fixture.identities.unavailable = true;

    assertFails(Code.IDENTITY_UNAVAILABLE, deactivate.execute(ROOT, CAIO));
    assertTrue(fixture.people.people.get(CAIO).active());
  }

  private static final class WithoutWayBack extends InMemoryPeople {

    @Override
    public Uni<ExternalIdentity> identityOf(PersonId id) {
      return Uni.createFrom().nullItem();
    }
  }
}
