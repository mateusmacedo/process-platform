package dev.processplatform.access.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;

class RefreshProfileTest {

  private static final ExternalIdentity ANA_AT_PROVIDER = new ExternalIdentity(
      "https://cognito.example/pool", "sub-1");
  private static final Profile ANA = new Profile("Ana", "ana@example.com");
  private static final Profile RENAMED = new Profile("Ana Maria",
      "ana@example.com");
  private static final PersonId ANA_ID = new PersonId("person-1");
  private static final Duration TIMEOUT = Duration.ofSeconds(2);

  private final InMemoryPeople people = new InMemoryPeople();
  private final InMemoryIdentityProfiles provider = new InMemoryIdentityProfiles();
  private final IdentifyPerson identifyPerson = new IdentifyPerson(people,
      new InMemoryMemberships(), provider, () -> ANA_ID);
  private final RefreshProfile refreshProfile = new RefreshProfile(
      identifyPerson, people, provider);

  private Person refresh() {
    return refreshProfile.execute(ANA_AT_PROVIDER).await().atMost(TIMEOUT);
  }

  private void registerAna() {
    people.register(new Person(ANA_ID, ANA), ANA_AT_PROVIDER).await()
        .atMost(TIMEOUT);
  }

  private void providerSays(Profile profile) {
    provider.profiles.put(ANA_AT_PROVIDER, profile);
  }

  @Test
  void registersTheUnknownPersonReadingTheProviderOnce() {
    providerSays(ANA);

    Person person = refresh();

    assertEquals(new Person(ANA_ID, ANA), person);
    assertEquals(1, provider.reads);
    assertEquals(0, people.profileUpdates);
  }

  @Test
  void updatesTheStoredProfileWhenTheProviderChangesIt() {
    registerAna();
    providerSays(RENAMED);

    Person person = refresh();

    assertEquals(RENAMED, person.profile());
    assertEquals(RENAMED, people.people.get(ANA_ID).profile());
    assertEquals(1, provider.reads);
    assertTrue(people.people.get(ANA_ID).active());
  }

  @Test
  void writesNothingWhenTheProfileIsTheSame() {
    registerAna();
    providerSays(ANA);

    refresh();

    assertEquals(0, people.profileUpdates);
  }

  @Test
  void keepsTheStoredProfileWhenTheProviderSendsNone() {
    registerAna();
    providerSays(new Profile(null, " "));

    assertEquals(ANA, refresh().profile());
    assertEquals(0, people.profileUpdates);
  }

  @Test
  void keepsTheConfirmedEmailWhenTheProviderHasNoConfirmedOne() {
    registerAna();
    providerSays(new Profile("Ana Maria", ""));

    assertEquals(new Profile("Ana Maria", ANA.email()), refresh().profile());
    assertEquals(1, people.profileUpdates);
  }

  @Test
  void writesNothingWhenOnlyTheConfirmedEmailIsMissing() {
    registerAna();
    providerSays(new Profile(ANA.name(), ""));

    assertEquals(ANA, refresh().profile());
    assertEquals(0, people.profileUpdates);
  }

  @Test
  void answersTheStoredPersonWhenTheProviderIsUnavailable() {
    registerAna();
    provider.failure = AccessError.identityUnavailable("fora do ar");

    assertEquals(ANA, refresh().profile());
    assertEquals(0, people.profileUpdates);
  }

  @Test
  void answersTheStoredPersonWhenTheProviderNoLongerKnowsTheIdentity() {
    registerAna();

    assertEquals(ANA, refresh().profile());
    assertEquals(0, people.profileUpdates);
  }

  @Test
  void letsAnUnexpectedFailureThrough() {
    registerAna();
    provider.failure = AccessError.conflict("outra coisa");

    AccessError failure = assertThrows(AccessError.class, this::refresh);

    assertEquals(AccessError.Code.CONFLICT, failure.code());
  }

  @Test
  void registersNobodyWhenTheProviderIsUnavailableOnFirstAccess() {
    provider.failure = AccessError.identityUnavailable("fora do ar");

    AccessError refused = assertThrows(AccessError.class, this::refresh);

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE, refused.code());
    assertTrue(people.people.isEmpty());
  }

  @Test
  void refusesADeactivatedPersonWithoutAskingTheProvider() {
    registerAna();
    people.changeActive(ANA_ID, false).await().atMost(TIMEOUT);
    providerSays(RENAMED);

    AccessError refused = assertThrows(AccessError.class, this::refresh);

    assertEquals(AccessError.Code.PERSON_INACTIVE, refused.code());
    assertEquals(0, provider.reads);
    assertEquals(ANA, people.people.get(ANA_ID).profile());
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class,
        () -> refreshProfile.execute(null));
    assertThrows(NullPointerException.class,
        () -> new RefreshProfile(null, people, provider));
    assertThrows(NullPointerException.class,
        () -> new RefreshProfile(identifyPerson, null, provider));
    assertThrows(NullPointerException.class,
        () -> new RefreshProfile(identifyPerson, people, null));
  }
}
