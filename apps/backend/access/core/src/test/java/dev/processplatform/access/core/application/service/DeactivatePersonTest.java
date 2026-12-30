package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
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
      fixture.identities, fixture.people, fixture.receipts);

  @Test
  void marksThePersonDisablesTheIdentityAndEndsTheSessions() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");

    await(once(deactivate.execute(ROOT, CAIO, fresh())));

    assertFalse(fixture.people.people.get(CAIO).active());
    assertTrue(fixture.identities.disabled.contains(caio));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");

    assertFails(Code.FORBIDDEN,
        once(deactivate.execute(actor(ANA), CAIO, fresh())));
    assertTrue(fixture.people.people.get(CAIO).active());
    assertFalse(fixture.identities.disabled.contains(caio));
  }

  @Test
  void answersNotFoundForAnUnknownPerson() {
    assertFails(Code.NOT_FOUND,
        once(deactivate.execute(ROOT, new PersonId("p-ghost"), fresh())));
  }

  @Test
  void refusesToDeactivateTheLastAdministrator() {
    ExternalIdentity ana = fixture.enrollAdmin(ANA, "Ana", "ana@example.com");

    assertFails(Code.LAST_PLATFORM_ADMIN,
        once(deactivate.execute(ROOT, ANA, fresh())));
    assertTrue(fixture.people.people.get(ANA).active());
    assertFalse(fixture.identities.disabled.contains(ana));
  }

  @Test
  void deactivatesAnAdministratorWhenAnotherOneKeepsActing() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    ExternalIdentity bia = fixture.enrollAdmin(BIA, "Bia", "bia@example.com");

    await(once(deactivate.execute(ROOT, BIA, fresh())));

    assertTrue(fixture.identities.disabled.contains(bia));
    assertTrue(fixture.identities.platformGroup.contains(bia));
  }

  @Test
  void doesNotCountADeactivatedAdministratorAsOneWhoActs() {
    fixture.enrollAdmin(ANA, "Ana", "ana@example.com");
    fixture.enrollAdmin(BIA, "Bia", "bia@example.com");
    await(once(deactivate.execute(ROOT, BIA, fresh())));

    assertFails(Code.LAST_PLATFORM_ADMIN,
        once(deactivate.execute(ROOT, ANA, fresh())));
    assertTrue(fixture.people.people.get(ANA).active());
  }

  @Test
  void deactivatesAnAdministratorWhoHasNoWayBackFromThePersonToTheProvider() {
    PlatformFixture legacy = new PlatformFixture(new WithoutWayBack());
    legacy.enrollAdmin(ANA, "Ana", "ana@example.com");
    ExternalIdentity bia = legacy.enrollAdmin(BIA, "Bia", "bia@example.com");

    await(once(
        new DeactivatePerson(legacy.identities, legacy.people, legacy.receipts)
            .execute(ROOT, BIA, fresh())));

    assertFalse(legacy.people.people.get(BIA).active());
    assertTrue(legacy.identities.disabled.contains(bia));
  }

  @Test
  void answersNotFoundForAPersonWithNoWayBackWhoIsNotInTheGroup() {
    PlatformFixture legacy = new PlatformFixture(new WithoutWayBack());
    legacy.enroll(CAIO, "Caio", "caio@example.com");

    assertFails(Code.NOT_FOUND,
        once(new DeactivatePerson(legacy.identities, legacy.people,
            legacy.receipts)
            .execute(ROOT, CAIO, fresh())));
    assertTrue(legacy.people.people.get(CAIO).active());
  }

  @Test
  void answersAlreadyInactiveAndReappliesTheProviderOnARepeat() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    await(once(deactivate.execute(ROOT, CAIO, fresh())));
    fixture.identities.disabled.remove(caio);
    fixture.identities.signedOut.remove(caio);

    assertFails(Code.ALREADY_INACTIVE,
        once(deactivate.execute(ROOT, CAIO, fresh())));

    assertTrue(fixture.identities.disabled.contains(caio));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void keepsThePersonBarredWhenTheProviderFailsOnDisabling() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    fixture.identities.unavailableOn.add("deactivate");

    assertFails(Code.IDENTITY_UNAVAILABLE,
        once(deactivate.execute(ROOT, CAIO, fresh())));
    assertFalse(fixture.people.people.get(CAIO).active());
    assertFalse(fixture.identities.disabled.contains(caio));

    fixture.identities.unavailableOn.clear();
    assertFails(Code.ALREADY_INACTIVE,
        once(deactivate.execute(ROOT, CAIO, fresh())));
    assertTrue(fixture.identities.disabled.contains(caio));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void keepsThePersonBarredWhenTheProviderFailsOnEndingTheSessions() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    fixture.identities.unavailableOn.add("endSessions");

    assertFails(Code.IDENTITY_UNAVAILABLE,
        once(deactivate.execute(ROOT, CAIO, fresh())));
    assertFalse(fixture.people.people.get(CAIO).active());
    assertTrue(fixture.identities.disabled.contains(caio));
    assertFalse(fixture.identities.signedOut.contains(caio));

    fixture.identities.unavailableOn.clear();
    assertFails(Code.ALREADY_INACTIVE,
        once(deactivate.execute(ROOT, CAIO, fresh())));
    assertTrue(fixture.identities.signedOut.contains(caio));
  }

  @Test
  void changesNothingWhenTheProviderIsDownFromTheStart() {
    fixture.enroll(CAIO, "Caio", "caio@example.com");
    fixture.identities.unavailable = true;

    assertFails(Code.IDENTITY_UNAVAILABLE,
        once(deactivate.execute(ROOT, CAIO, fresh())));
    assertTrue(fixture.people.people.get(CAIO).active());
  }

  private static final class WithoutWayBack extends InMemoryPeople {

    @Override
    public Uni<ExternalIdentity> identityOf(PersonId id) {
      return Uni.createFrom().nullItem();
    }
  }
}
