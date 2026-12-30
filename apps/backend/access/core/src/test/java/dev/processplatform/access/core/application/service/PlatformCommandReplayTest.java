package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.KEY;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.answered;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.identityOf;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.replayed;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ROOT;
import static dev.processplatform.access.core.application.service.LegalWorkspace.assertFails;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import org.junit.jupiter.api.Test;

class PlatformCommandReplayTest {

  private final KeyedLegalWorkspace legal = new KeyedLegalWorkspace();

  @Test
  void repeatsTheCreatedPerson() {
    CreatePerson create = new CreatePerson(legal.identities, legal.people,
        legal.ids(PersonId::new), legal.receipts);
    Replayable<Person> first = answered(
        create.execute(ROOT, "Duda Alves", "duda@example.com", KEY));

    Replayable<Person> second = replayed(
        create.execute(ROOT, "Duda Alves", "duda@example.com", KEY));

    assertEquals(first.value(), second.value());
  }

  @Test
  void redoesTheProviderStepsWhenTheDeactivationIsRepeated() {
    answered(deactivate().execute(ROOT, CAIO, KEY));
    legal.identities.disabled.clear();
    legal.identities.signedOut.clear();

    replayed(deactivate().execute(ROOT, CAIO, KEY));

    assertTrue(legal.identities.disabled.contains(identityOf(CAIO)));
    assertTrue(legal.identities.signedOut.contains(identityOf(CAIO)));
  }

  @Test
  void endsTheSessionsWhenTheDeactivationStoppedBeforeThem() {
    legal.identities.unavailableOn.add("endSessions");
    assertFails(AccessError.Code.IDENTITY_UNAVAILABLE,
        deactivate().execute(ROOT, CAIO, KEY));
    legal.identities.unavailableOn.clear();

    replayed(deactivate().execute(ROOT, CAIO, KEY));

    assertTrue(legal.identities.signedOut.contains(identityOf(CAIO)));
  }

  @Test
  void leavesTheProviderAloneWhenThePersonIsActiveAgain() {
    answered(deactivate().execute(ROOT, CAIO, KEY));
    await(reactivate().execute(ROOT, CAIO, Keyed.fresh()));

    replayed(deactivate().execute(ROOT, CAIO, KEY));

    assertFalse(legal.identities.disabled.contains(identityOf(CAIO)));
  }

  @Test
  void keepsNoReceiptForAWriteThatChangesNothing() {
    await(deactivate().execute(ROOT, CAIO, Keyed.fresh()));
    int afterTheFirst = legal.receipts.written().size();

    assertFails(AccessError.Code.ALREADY_INACTIVE,
        deactivate().execute(ROOT, CAIO, KEY));

    assertEquals(afterTheFirst, legal.receipts.written().size());
  }

  @Test
  void repeatsTheReactivation() {
    await(deactivate().execute(ROOT, CAIO, Keyed.fresh()));
    answered(reactivate().execute(ROOT, CAIO, KEY));

    replayed(reactivate().execute(ROOT, CAIO, KEY));

    assertFalse(legal.identities.disabled.contains(identityOf(CAIO)));
  }

  @Test
  void repeatsTheGrantedAdministration() {
    GrantPlatformAdmin grant = new GrantPlatformAdmin(legal.identities,
        legal.people, legal.receipts);
    answered(grant.execute(ROOT, CAIO, KEY));

    replayed(grant.execute(ROOT, CAIO, KEY));

    assertEquals(1, legal.receipts.written().size());
  }

  @Test
  void repeatsTheRevokedAdministration() {
    legal.identities.platformGroup.add(identityOf(BIA));
    legal.identities.platformGroup.add(identityOf(CAIO));
    RevokePlatformAdmin revoke = new RevokePlatformAdmin(legal.identities,
        legal.people, legal.receipts);
    answered(revoke.execute(ROOT, CAIO, KEY));

    replayed(revoke.execute(ROOT, CAIO, KEY));

    assertEquals(1, legal.receipts.written().size());
  }

  @Test
  void answersUnavailableOnARepeatWhileAReplicaStillSeesThePersonActive() {
    Person before = legal.people.people.get(CAIO);
    legal.identities.unavailableOn.add("deactivate");
    assertFails(AccessError.Code.IDENTITY_UNAVAILABLE,
        deactivate().execute(ROOT, CAIO, KEY));
    legal.people.replicaStillSees(before);

    assertFails(AccessError.Code.IDENTITY_UNAVAILABLE,
        deactivate().execute(ROOT, CAIO, KEY));
  }

  @Test
  void endsTheSessionsOnARepeatWhileAReplicaStillSeesThePersonActive() {
    Person before = legal.people.people.get(CAIO);
    legal.identities.unavailableOn.add("endSessions");
    assertFails(AccessError.Code.IDENTITY_UNAVAILABLE,
        deactivate().execute(ROOT, CAIO, KEY));
    legal.identities.unavailableOn.clear();
    legal.people.replicaStillSees(before);

    replayed(deactivate().execute(ROOT, CAIO, KEY));

    assertTrue(legal.identities.signedOut.contains(identityOf(CAIO)));
  }

  @Test
  void doesNotCountAsARepeatTheReceiptOfTheSameAttempt() {
    legal.identities.failingOnce.add("deactivate");

    boolean countedAsRepeat = await(deactivate().execute(ROOT, CAIO, KEY)
        .map(Replayable::replayed).onFailure(AccessError.class)
        .recoverWithItem(false));

    assertFalse(countedAsRepeat);
  }

  // NOTE: guarda da correção acima: deixar de contar a repetição não pode
  // deixar de refazer os passos do provedor.
  @Test
  void neverAnswersSuccessWhileTheSessionsAreStillOpen() {
    legal.identities.failingOnce.add("endSessions");

    boolean succeeded = await(
        deactivate().execute(ROOT, CAIO, KEY).replaceWith(true)
            .onFailure(AccessError.class).recoverWithItem(false));

    assertTrue(!succeeded
        || legal.identities.signedOut.contains(identityOf(CAIO)));
  }

  @Test
  void keepsNoReceiptWhenTheProviderFailsOnGrantingTheAdministration() {
    legal.identities.unavailableOn.add("addToPlatformGroup");
    GrantPlatformAdmin grant = new GrantPlatformAdmin(legal.identities,
        legal.people, legal.receipts);

    assertFails(AccessError.Code.IDENTITY_UNAVAILABLE,
        grant.execute(ROOT, CAIO, KEY));

    assertTrue(legal.receipts.written().isEmpty());
  }

  private DeactivatePerson deactivate() {
    return new DeactivatePerson(legal.identities, legal.people,
        legal.receipts);
  }

  private ReactivatePerson reactivate() {
    return new ReactivatePerson(legal.identities, legal.people,
        legal.receipts);
  }
}
