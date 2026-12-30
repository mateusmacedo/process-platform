package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.Keyed.once;
import static dev.processplatform.access.core.application.service.Keyed.fresh;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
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

class ReactivatePersonTest {

  private final PlatformFixture fixture = new PlatformFixture();
  private final DeactivatePerson deactivate = new DeactivatePerson(
      fixture.identities, fixture.people, fixture.receipts);
  private final ReactivatePerson reactivate = new ReactivatePerson(
      fixture.identities, fixture.people, fixture.receipts);

  @Test
  void enablesTheIdentityAndMarksThePersonAsActive() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    await(once(deactivate.execute(ROOT, CAIO, fresh())));

    await(once(reactivate.execute(ROOT, CAIO, fresh())));

    assertTrue(fixture.people.people.get(CAIO).active());
    assertFalse(fixture.identities.disabled.contains(caio));
  }

  @Test
  void refusesWhoDoesNotAdministerThePlatform() {
    fixture.enroll(CAIO, "Caio", "caio@example.com");
    await(once(deactivate.execute(ROOT, CAIO, fresh())));

    assertFails(Code.FORBIDDEN,
        once(reactivate.execute(actor(ANA), CAIO, fresh())));
    assertFalse(fixture.people.people.get(CAIO).active());
  }

  @Test
  void answersNotFoundForAnUnknownPerson() {
    assertFails(Code.NOT_FOUND,
        once(reactivate.execute(ROOT, new PersonId("p-ghost"), fresh())));
  }

  @Test
  void answersAlreadyActiveForAPersonWhoIsActive() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");

    assertFails(Code.ALREADY_ACTIVE,
        once(reactivate.execute(ROOT, CAIO, fresh())));
    assertFalse(fixture.identities.disabled.contains(caio));
  }

  @Test
  void keepsThePersonBarredWhenTheProviderFails() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    await(once(deactivate.execute(ROOT, CAIO, fresh())));
    fixture.identities.unavailableOn.add("reactivate");

    assertFails(Code.IDENTITY_UNAVAILABLE,
        once(reactivate.execute(ROOT, CAIO, fresh())));
    assertFalse(fixture.people.people.get(CAIO).active());
    assertTrue(fixture.identities.disabled.contains(caio));

    fixture.identities.unavailableOn.clear();
    await(once(reactivate.execute(ROOT, CAIO, fresh())));
    assertTrue(fixture.people.people.get(CAIO).active());
  }

  @Test
  void convergesWhenTheMarkWasLostAfterEnablingTheProvider() {
    ExternalIdentity caio = fixture.enroll(CAIO, "Caio", "caio@example.com");
    await(once(deactivate.execute(ROOT, CAIO, fresh())));
    await(fixture.identities.reactivate(caio));

    await(once(reactivate.execute(ROOT, CAIO, fresh())));

    assertTrue(fixture.people.people.get(CAIO).active());
  }
}
